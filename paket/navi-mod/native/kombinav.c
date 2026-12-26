/*
 * libkombinav.so: liest CarPlay-Routendaten im iPhone-Treiberprozess (mm-ipod) mit.
 * Geraet: VW MIB2 Standard Delphi, MST2_EU_VW_P0231D, ipod-drvr-iap2.so CRC32 5cd6589e. Kein anderes.
 * Stand 25.12.2026: Laden, Anmeldung, Start-Anfrage und Routendaten im Auto bestaetigt, ebenso
 * das Nachlesen (Punkt 6): Nachrichten kommen seitdem im Abstand von rund 7 ms statt 2 s.
 *
 * Arbeitsweise (Vorbild: tetesh/mst2-delphi-mod, src/carplay, PolyForm Noncommercial 1.0.0, siehe LICENSE.md):
 *  1. Konstruktor: prueft Datei und Speicherbild des Treibers byte-genau. Passt etwas nicht: nichts tun.
 *  2. Traegt Zeile 0x52 in iap2_ctrl_msg_table ein, damit der Treiber die Nachrichten als bekannt
 *     behandelt und den Empfangspuffer selbst zurueckgibt.
 *  3. Haengt an die Identifikation die Komponente 30 und fuenf Nachrichten-IDs an, aber nur solange
 *     das iPhone noch nichts abgelehnt hat. Danach meldet sich der Treiber wie ab Werk an.
 *  4. Beobachtet den Aufruf ipod_log("Not a reply") in link_handle_reply. Nur kopieren, nie auswerten.
 *  5. Eigener Thread: schreibt nach /dev/shmem/kombinav.ring und sendet 0x5200 mit der Treiberfunktion
 *     link_send_raw_message. Dateien werden je Zugriff geoeffnet und geschlossen,
 *     weil mm-ipod beim Start (procmgr_daemon) fremde Deskriptoren schliesst.
 *  6. Liest nach jedem Weckruf alle wartenden Pakete statt nur eines (Funktion empfang). Idee auch in
 *     mst2-cluster-nav (native/src/ipod/ipod.c, recv_all); Adressen und Bedingungen hier eigene.
 * Programmcode des Treibers wird nicht veraendert, nur vier Datenzeiger.
 */
typedef unsigned char u8;
typedef unsigned short u16;
typedef unsigned int u32;

/* libc / Lader (QNX 6.5), bewusst ohne SDK-Header */
extern int open(const char *, int, ...);
extern int close(int);
extern int read(int, void *, u32);
extern int pwrite(int, const void *, u32, int);
extern int ftruncate(int, int);
extern int unlink(const char *);
extern int getpid(void);
extern int usleep(u32);
extern int clock_gettime(int, void *);
extern void *memcpy(void *, const void *, u32);
extern void *memmove(void *, const void *, u32);
extern void *memset(void *, int, u32);
extern char *getenv(const char *);
extern void *dlopen(const char *, int);
extern void *dlsym(void *, const char *);
extern int pthread_create(void *, const void *, void *(*)(void *), void *);
extern int pthread_detach(int);
extern int pthread_mutex_unlock(void *);
extern int *__get_errno_ptr(void);
#define errno (*__get_errno_ptr())

#define O_RDONLY 0
#define O_RDWR 2
#define O_NONBLOCK 0x80
#define O_CREAT 0x100
#define RTLD_LAZY 1
#define RTLD_GLOBAL 0x100
#define CLOCK_MONOTONIC 2

#define TREIBER "/extbin/apps/lib/ipod-drvr-iap2.so"
#define RING "/dev/shmem/kombinav.ring"
#define ZUSTAND "/dev/shmem/kombinav.zustand"   /* eine Textzeile fuer status.sh, das Radio hat kein od/dd */
#define ABGELEHNT "/dev/shmem/kombinav.abgelehnt"
#define NEU "/dev/shmem/kombinav.neu"   /* Strichliste des Startskripts: 3 kurze Laeufe -> Werk */
#define PAKETE "/dev/shmem/kombinav.pakete" /* "nachgeholt hoechstens Grenze" fuer status.sh */
#define START "/dev/shmem/kombinav.start"   /* "Schritt Fehlernummer Versuche" fuer status.sh */
enum {
    TREIBER_LEN = 731311,
    A_MODUL = 0x2616c, A_TABELLE = 0xab070, A_FUNCS = 0xa7cf0, A_BLOB = 0x1d024,
    A_ORT = 0xa188,            /* ident_info_gpscomp */
    A_GOT_LOG = 0xa7bf0,       /* GOT-Eintrag ipod_log */
    A_ROH = 0x101d4,           /* link_send_raw_message */
    A_LR = 0x10958,            /* Ruecksprung nach ipod_log("Not a reply") */
    ZEILE = 0x52,
    A_EMPFANG = 0xa7dc8,       /* iap2_drvr +0x20: Zeiger auf transport_recv_pkt, nur usbdevice_pulse liest ihn */
    A_EMPFANG_ECHT = 0x1fe04,  /* transport_recv_pkt */
    SLOTS = 128, SLOT = 2048, KOPF = 4096, NUTZ_MAX = 2016,
    WARTE = 128,
    RUNDEN = 32                /* hoechstens so viele Aufrufe je Weckruf */
};
#define TREIBER_CRC 0x5cd6589eu
#define TRANSPORT_SUMME 0x522d32eeu /* usbdevice_data_recv, beim Bau gegen die Datei geprueft */
#define CODE_NAUSGABE 0xebffd025u /* 0x10954: bl ipod_log, unten beim Bau gegen die Datei geprueft */

struct beschreibung { const char *name; u16 flags, antwort; void *handler; };
struct gruppe { const char *name; struct beschreibung *info; u32 anzahl; };

/* Der Treiber setzt bei Ablehnung ein Flag in diesen Eintraegen: muss beschreibbar sein. */
static struct beschreibung tabelle52[5] = {
    { 0, 0, 0, 0 },
    { "RouteGuidanceUpdate", 2, 0, 0 },
    { "RouteGuidanceManeuverUpdate", 2, 0, 0 },
    { 0, 0, 0, 0 },
    { "RouteGuidanceLaneUpdate", 2, 0, 0 },
};

struct eintrag { u32 generation, zeit; u16 id, len; u8 daten[NUTZ_MAX]; };
static struct eintrag warte[WARTE];
/* genau ein Erzeuger (Empfangsthread, per `belegt` abgesichert), ein Verbraucher (Arbeiter) */
static u32 w_kopf, w_ende, verworfen, belegt;
static u32 generation, zustand, aus, akzeptiert, empfangen;
static u32 thread_da, angemeldet;          /* nur Empfangsthread */
/* alle threaduebergreifenden Zugriffe atomar (dmb), damit Reihenfolge und Sichtbarkeit gesichert sind */
#define LIES(v) __atomic_load_n(&(v), __ATOMIC_SEQ_CST)
#define SETZE(v, x) __atomic_store_n(&(v), (x), __ATOMIC_SEQ_CST)
#define PLUS(v, x) ((void)__atomic_fetch_add(&(v), (x), __ATOMIC_SEQ_CST))
static u32 nachgeholt, hoechst, grenze;    /* Zaehler des Nachlesens */
static int (*empfang_echt)(void *);
static int (*serie_ort)(void *, void *);
static int (*blob)(void *, void *, u32, const void *, u32);
static int (*roh_senden)(void *, const void *, u32);
static u8 *geraet_jetzt;                   /* iap2_drvr, statisch im Treiber, wird nie freigegeben */
__attribute__((visibility("hidden"), used)) void *kn_log;
__attribute__((visibility("hidden"), used)) u32 kn_lr;

static u32 be16(const u8 *p) { return (u32)p[0] << 8 | p[1]; }
static void wr16(u8 *p, u32 v) { p[0] = (u8)(v >> 8); p[1] = (u8)v; }
static void wr32(u8 *p, u32 v) { wr16(p, v >> 16); wr16(p + 2, v); }
static u32 rd32(const void *p) { return *(const volatile u32 *)p; }

__attribute__((noinline)) static u32 crc(u32 c, const u8 *p, u32 n)
{
    static const u32 t[16] = {
        0x00000000, 0x1db71064, 0x3b6e20c8, 0x26d930ac, 0x76dc4190, 0x6b6b51f4, 0x4db26158, 0x5005713c,
        0xedb88320, 0xf00f9344, 0xd6d6a3e8, 0xcb61b38c, 0x9b64c2b0, 0x86d3d2d4, 0xa00ae278, 0xbdbdf21c };
    c = ~c;
    while (n--) { c ^= *p++; c = c >> 4 ^ t[c & 15]; c = c >> 4 ^ t[c & 15]; }
    return ~c;
}
static u32 ms(void)
{
    struct { u32 s; int ns; } t = { 0, 0 };
    if (clock_gettime(CLOCK_MONOTONIC, &t)) return 0;
    return t.s * 1000u + (u32)t.ns / 1000000u;
}

/* ------------------------------------------------ Arbeiter ------------------------------------------------ */
static u8 slotpuffer[SLOT];

static int ring_kopf(int fd, u32 seq, u32 schlag)
{
    u8 k[64];
    memset(k, 0, sizeof k);
    k[0] = 'K'; k[1] = 'N'; k[2] = 'V'; k[3] = '1';
    wr32(k + 4, LIES(generation)); wr32(k + 8, seq); wr32(k + 12, schlag); wr32(k + 16, LIES(aus) >= 2 ? 5 : LIES(zustand));
    wr32(k + 20, SLOTS); wr32(k + 24, SLOT); wr32(k + 28, LIES(verworfen)); wr32(k + 32, (u32)getpid());
    wr32(k + 36, LIES(nachgeholt)); wr32(k + 40, LIES(hoechst)); wr32(k + 44, LIES(grenze));
    return pwrite(fd, k, sizeof k, 0) == (int)sizeof k;
}

/* "Z\n", Z = 0..6. Nur bei Aenderung, nur vom Arbeiter. */
static int zustand_text(u32 z)
{
    char t[2] = { (char)('0' + z), '\n' };
    int fd = open(ZUSTAND, O_RDWR | O_CREAT | O_NONBLOCK, 0644), ok;
    if (fd < 0) return 0;
    ok = pwrite(fd, t, 2, 0) == 2;
    close(fd);
    return ok;
}

/* Wie weit kam die Anfrage nach Routendaten? Feste Laenge, damit kein alter Rest stehen bleibt. */
enum { S_NICHT_BEREIT = 1, S_LAEUFT = 2, S_FEHLER = 3, S_GESENDET = 4, S_USB = 5 };
static void start_text(u32 schritt, u32 fehler, u32 versuche)
{
    char t[9] = { (char)('0' + schritt), ' ', ' ', ' ', ' ', ' ', ' ', ' ', '\n' };
    int fd;
    if (fehler > 999) fehler = 999;
    if (fehler > 99) t[2] = (char)('0' + fehler / 100);
    if (fehler > 9) t[3] = (char)('0' + fehler / 10 % 10);
    t[4] = (char)('0' + fehler % 10);
    if (versuche > 9) t[6] = (char)('0' + versuche / 10 % 10);
    t[7] = (char)('0' + versuche % 10);
    fd = open(START, O_RDWR | O_CREAT | O_NONBLOCK, 0644);
    if (fd < 0) return;
    (void)pwrite(fd, t, sizeof t, 0);
    close(fd);
}

/* Drei Zahlen, je 7 Stellen rechtsbuendig, feste Laenge. Nur vom Arbeiter. */
static void pakete_text(u32 a, u32 b, u32 c)
{
    char t[24];
    u32 z[3] = { a, b, c };
    for (u32 i = 0; i < 3; ++i) {
        u32 v = z[i] > 9999999 ? 9999999 : z[i];
        for (u32 k = 0; k < 7; ++k) { t[i * 8 + 6 - k] = (char)(k && !v ? ' ' : '0' + v % 10); v /= 10; }
        t[i * 8 + 7] = i == 2 ? '\n' : ' ';
    }
    int fd = open(PAKETE, O_RDWR | O_CREAT | O_NONBLOCK, 0644);
    if (fd < 0) return;
    (void)pwrite(fd, t, sizeof t, 0);
    close(fd);
}

/* Bis 25.12.2026 ging die Anfrage ueber open("/dev/ipod0") + MsgSend. Das kann aus mm-ipod heraus nie klappen:
 * Der Kernel laesst beim Aufloesen eines Pfads den Anbieter aus, wenn er selbst der Aufrufer ist
 * (procnto 0xfe031a68), ausser er hat sich mit _RESMGR_FLAG_SELF (0x200) angemeldet. mm-ipod nimmt 0x100 (0x103c70).
 * Deshalb hier genau das, was der Treiber mit dieser Nachricht (0x3000) tut: iap2_msg prueft bei 0xe500, ob die
 * Verbindung bereit ist, und ruft bei 0xf634 link_send_raw_message(geraet, daten, laenge). Die Funktion sperrt selbst
 * (Paketliste, Paket, Verbindung); auch der Treiber ruft sein link_send_pkt aus mehreren Threads.
 * Restrisiko wie bei jedem Sendevorgang des Treibers: Er nimmt beim Senden erst die Paket-, dann die Verbindungssperre
 * (0xff34/0xff70), beim Empfang umgekehrt (0x11b98/0x11ea4). Treffen sich beide in diesen wenigen Befehlen, blockieren
 * sie sich. Deshalb selten senden und aufhoeren, sobald Daten kommen.
 * Rueckgabe: 0 gesendet und vom iPhone quittiert, sonst Fehler. */
static int start_senden(u32 versuche)
{
    /* Zwei von drei Versuchen bitten zusaetzlich um App-Name (1), "App fuehrt" (2) und Ausfahrtangaben (3), alle ohne
     * Inhalt. Jeder dritte ist die einfache Fassung, die im Auto bewaehrt ist. Nicht dauerhaft wechseln:
     * Ohne laufende Route kommen auch auf eine gute Anfrage keine Daten. */
    static const u8 start[24] = { 0x40, 0x40, 0, 24, 0x52, 0x00, 0, 6, 0, 0, 0, 16, 0, 4, 0, 1, 0, 4, 0, 2, 0, 4, 0, 3 };
    static const u8 einfach[12] = { 0x40, 0x40, 0, 12, 0x52, 0x00, 0, 6, 0, 0, 0, 16 };
    u8 *g = LIES(geraet_jetzt);
    int rc;
    /* +0x5c: Bit 0 = iPhone hat das Radio bestaetigt (0xaa05), Bit 1 = Anmeldung angenommen (0x1d02).
     * iap2_msg verlangt nur Bit 1; erst mit beiden startet der Treiber seine eigenen Dienste (0x12370, 0x123dc). */
    if (!g || (rd32(g + 0x5c) & 3) != 3) { start_text(S_NICHT_BEREIT, 0, versuche); return -1; }
    start_text(S_LAEUFT, 0, versuche);          /* bleibt das stehen, haengt der Aufruf */
    errno = 0;
    rc = versuche != (versuche * 43 >> 7) * 3 /* ohne Division, bis 127 */ ? roh_senden(g, start, sizeof start) : roh_senden(g, einfach, sizeof einfach);
    /* 12 kein Paket, 22 zu lang, 260 keine Quittung. Negativ: USB- oder Sperrfehler; errno ist dann nur ein Hinweis,
     * weil der Treiber zwischen Fehler und Rueckkehr noch protokolliert. */
    if (rc) start_text(rc > 0 ? S_FEHLER : S_USB, rc > 0 ? (u32)rc : (u32)errno, versuche);
    else start_text(S_GESENDET, 0, versuche);
    return rc;
}

static void *arbeiter(void *unbenutzt)
{
    u32 seq = 0, schlag = 0, takt = 0, gen = 0, gestartet = 0, versuche = 0, naechster = 0, angelegt = 0, gemeldet = 99, gemeldet_n = 0xffffffffu;
    (void)unbenutzt;
    for (;;) {
        u32 kopf = LIES(w_kopf), ende = w_ende, g = LIES(generation), a = LIES(aus);
        if (gen != g) { gen = g; gestartet = versuche = naechster = 0; }

        if (kopf - ende > WARTE) {              /* darf nie vorkommen: Warteschlange verwerfen */
            PLUS(verworfen, 1); SETZE(w_ende, kopf);
        } else if (kopf != ende || takt % 10 == 0) {
            int fd = open(RING, O_RDWR | O_CREAT | O_NONBLOCK, 0644);
            if (fd >= 0) {
                if (!angelegt) angelegt = ring_kopf(fd, seq, schlag) && !ftruncate(fd, KOPF + SLOTS * SLOT);
                for (; ende != kopf; ++ende) {
                    const struct eintrag *e = &warte[ende % WARTE];
                    memset(slotpuffer, 0, sizeof slotpuffer);
                    wr32(slotpuffer, seq + 1); wr32(slotpuffer + 4, e->generation); wr32(slotpuffer + 8, e->zeit);
                    wr16(slotpuffer + 12, e->id); wr16(slotpuffer + 14, e->len);
                    memcpy(slotpuffer + 16, e->daten, e->len);
                    wr32(slotpuffer + 2040, crc(0, slotpuffer, 16u + e->len));
                    wr32(slotpuffer + 2044, seq + 1);
                    if (pwrite(fd, slotpuffer, SLOT, (int)(KOPF + seq % SLOTS * SLOT)) == SLOT) ++seq;
                    else PLUS(verworfen, 1);
                    SETZE(w_ende, ende + 1);
                }
                if (takt % 10 == 0) ++schlag;
                (void)ring_kopf(fd, seq, schlag);
                close(fd);
            } else {
                PLUS(verworfen, kopf - ende);
                SETZE(w_ende, kopf);
            }
        }
        if (!a && takt % 20 == 0) {             /* SD-Notschalter auch im laufenden Betrieb, wirkt wie eine Ablehnung */
            static const char *const schalter[2] = { "/sdc1/kombimod-aus", "/sdc2/kombimod-aus" };
            for (u32 i = 0; i < 2; ++i) {
                int fd = open(schalter[i], O_RDONLY | O_NONBLOCK);
                if (fd >= 0) { close(fd); SETZE(zustand, 5); SETZE(aus, 2); a = 2; }
            }
        }
        if (a == 2 && takt % 10 == 0) {         /* iPhone hat abgelehnt: bis zum Neustart des Radios nicht mehr vorladen */
            int fd = open(ABGELEHNT, O_RDWR | O_CREAT | O_NONBLOCK, 0644);
            if (fd >= 0) { close(fd); SETZE(aus, 3); }
        }
        if (takt % 10 == 0) {
            u32 z = LIES(aus) >= 2 ? 5 : LIES(zustand);
            if (z != gemeldet && z <= 6 && zustand_text(z)) gemeldet = z;
        }
        if (takt % 50 == 0) {
            u32 n = LIES(nachgeholt);
            if (n != gemeldet_n) { pakete_text(n, LIES(hoechst), LIES(grenze)); gemeldet_n = n; }
        }
        /* Start erst 2 s nach Annahme, Wiederholung alle 30 s, hoechstens 40-mal, nur bis Daten kommen.
         * Nach einem Fehler schon nach 5 s. Wie weit es kam, steht in START.
         * Bleibt der Aufruf haengen, steht nur dieser Thread: der Herzschlag endet, Java nimmt die Anzeige zurueck. */
        if (gen && LIES(akzeptiert) == gen && !a && LIES(empfangen) != gen && versuche < 40) {
            if (!naechster) naechster = takt + 20;
            else if ((int)(takt - naechster) >= 0) {
                ++versuche;
                if (!start_senden(versuche)) {
                    u32 zwei = 2;
                    gestartet = 1;
                    (void)__atomic_compare_exchange_n(&zustand, &zwei, 3, 0, __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST);
                }
                naechster = takt + (gestartet ? 300 : 50);
            }
        }
        if (takt == 200) (void)unlink(NEU);     /* 20 s stabil */
        ++takt;
        usleep(100000);
    }
    return 0;
}

/* ------------------------------------------------ Beobachter ------------------------------------------------ */
/* Laeuft im Empfangsthread des Treibers. Kein Warten, kein malloc, keine Datei. */
__attribute__((visibility("hidden"), used, noinline)) void kn_beobachte(const u32 *r)
{
    int err = errno;
    /* link_handle_reply legt sein Argument (Paket) auf [sp,#0xc] ab; r zeigt auf 14 gesicherte Register */
    const u8 *paket = (const u8 *)rd32(r + 14 + 3);
    if (paket && !LIES(aus)) {
        const u8 *roh = (const u8 *)rd32(paket + 0x18), *n = (const u8 *)rd32(paket + 0x24);
        u32 gesamt = rd32(paket + 0x1c);
        if (roh && n == roh + 9 && gesamt >= 9 + 6 && gesamt <= 65535) {
            u32 len = be16(n + 2), id = be16(n + 4);
            if (be16(n) == 0x4040 && len >= 6 && len <= gesamt - 9) {
                if (id == 0x1d02) {
                    if (angemeldet) { SETZE(zustand, 2); SETZE(akzeptiert, angemeldet); }
                } else if (id == 0x1d03) {
                    if (angemeldet) { angemeldet = 0; SETZE(aus, 2); SETZE(zustand, 5); }
                } else if ((id == 0x5201 || id == 0x5202 || id == 0x5204) && angemeldet) {
                    /* Sperre zuerst, dann Fuellstand lesen; nie warten */
                    if (len - 6 > NUTZ_MAX || __atomic_exchange_n(&belegt, 1, __ATOMIC_SEQ_CST)) {
                        PLUS(verworfen, 1);
                    } else {
                        u32 kopf = LIES(w_kopf);
                        if (kopf - LIES(w_ende) >= WARTE) {
                            PLUS(verworfen, 1);
                        } else {
                            struct eintrag *e = &warte[kopf % WARTE];
                            e->generation = angemeldet; e->zeit = ms();
                            e->id = (u16)id; e->len = (u16)(len - 6);
                            memcpy(e->daten, n + 6, len - 6);
                            SETZE(w_kopf, kopf + 1);
                            SETZE(empfangen, angemeldet); SETZE(zustand, 4);
                        }
                        SETZE(belegt, 0);
                    }
                }
            }
        }
    }
    errno = err;
}

/* Ersatz fuer den GOT-Eintrag ipod_log: Register sichern, bei der einen Aufrufstelle beobachten,
 * dann mit unveraenderten Registern und Stapel in das echte ipod_log springen. */
__attribute__((naked, used)) static void log_huelle(void)
{
    __asm__ volatile(
        "ldr   ip, 1f\n"
        "2: add ip, pc, ip\n"
        "ldr   ip, [ip]\n"
        "cmp   lr, ip\n"
        "bne   3f\n"
        "push  {r0-r12, lr}\n"
        "mov   r0, sp\n"
        "bl    kn_beobachte\n"
        "pop   {r0-r12, lr}\n"
        "3: ldr ip, 4f\n"
        "5: add ip, pc, ip\n"
        "ldr   ip, [ip]\n"
        "bx    ip\n"
        "1: .word kn_lr - (2b + 8)\n"
        "4: .word kn_log - (5b + 8)\n");
}

/* ------------------------------------------------ Nachlesen ------------------------------------------------ */
/* Der 2-s-Takt (25.12.2026): usbdevice_pulse ruft je Weckruf genau einmal transport_recv_pkt, und das verarbeitet genau
 * EIN Paket. Treffen zwei Pakete auf einen Weckruf (usbdevice_upcall fasst gleiche Ereignisse zusammen), bleibt eines
 * liegen. Das Radio erlaubt dem iPhone nur ein offenes Paket (Fenster 1, link_setup 0x11744). Das liegengebliebene wird
 * erst quittiert, wenn das iPhone nach 2000 ms wiederholt und damit weckt, und so bei jeder weiteren Nachricht.
 * Deshalb hier: nach dem Werksaufruf weiterlesen, solange wirklich noch etwas da ist.
 *
 * - Nur nach angenommener Anmeldung (0x1d02) und stehender Verbindung (link+0x10 Bit 0). Vorher baut link_setup die
 *   Paketliste um (0x1198c); da darf kein zusaetzlicher Aufruf hineinlaufen.
 * - usbdevice_data_recv gibt die USB-Sperre (utp+0x4c) beim leeren Lesen nicht frei (0x1294..0x1364, Werksfehler; im Werk
 *   raeumt usbdevice_pulse das auf). Vor jedem weiteren Aufruf muss sie frei sein, sonst droht ein Stillstand.
 *   pthread_mutex_unlock aendert nichts und liefert 1, wenn dieser Thread sie nicht haelt (libc 0x1f7ac).
 * - Andere Pool-Threads werden nicht ausgesperrt: Einer kann gerade auf genau die Quittung warten, die hier ankommt.
 * - Notschalter, Ablehnung (aus), Abstecken und jede Abweichung: genau ein Aufruf wie ab Werk. */
static u32 utp_gut;                        /* 0 ungeprueft, 1 bekannter Transport, 2 fremd */
static u32 utp_pruefen(const u8 *utp)
{
    /* Ist +0x2c wirklich usbdevice_data_recv (0x1258..0x136b) aus ipod-transport-usbdevice.so P0231D? */
    u32 z = LIES(utp_gut);
    if (!z) {
        const u8 *f = (const u8 *)rd32(utp + 0x2c);
        u32 summe = 0;
        z = 2;
        if (f && ((u32)f & 0xfff) == 0x258) {
            for (u32 i = 0; i < 0x114; i += 4) summe = (summe << 5 | summe >> 27) + rd32(f + i);
            if (summe == TRANSPORT_SUMME) z = 1;
        }
        SETZE(utp_gut, z);
    }
    return z == 1;
}

static int empfang(void *geraet)
{
    u8 *g = geraet, *link = g ? (u8 *)rd32(g + 0x78) : 0;
    u32 a = LIES(akzeptiert);
    int bereit = a && a == LIES(generation) && !LIES(aus) && link && (rd32(link + 0x10) & 1);
    int rc = empfang_echt(geraet), err = errno;
    u8 *host, *utp;
    if (!bereit || !(host = (u8 *)rd32(g + 0x14)) || !(utp = (u8 *)rd32(host + 0x40)) || !utp_pruefen(utp)) {
        errno = err;
        return rc;
    }
    u32 rest0 = 0xffffffffu, usb0 = 0xffffffffu, n = 0;
    for (;;) {
        (void)pthread_mutex_unlock(utp + 0x4c);
        const u8 *usb = (const u8 *)rd32(utp + 0x10);
        if (LIES(aus) || !usb || rd32(usb + 0x88)) break;       /* abgeschaltet, abgesteckt oder Ende */
        u32 rest = rd32(link + 0x4c) - rd32(link + 0x48), menge = rd32(usb + 0x7c);
        if (n && (rest != rest0 || menge != usb0)) PLUS(nachgeholt, 1);
        if (!(menge || (rest >= 9 && rest <= 65536)) || (rest == rest0 && menge == usb0)) break;
        if (n >= RUNDEN - 1) { PLUS(grenze, 1); break; }
        rest0 = rest; usb0 = menge; ++n;
        (void)empfang_echt(geraet);
    }
    if (n > LIES(hoechst)) SETZE(hoechst, n);
    errno = err;
    return rc;
}

/* ------------------------------------------------ Identifikation ------------------------------------------------ */
static u32 komponente30(u8 *o)
{
    static const char name[19] = "Instrument Cluster";
    static const u16 feld[9] = { 16, 0, 255, 255, 255, 255, 32, 255, 8 };
    u32 at = 0;
    for (u32 id = 0; id < 9; ++id) {
        u32 n = id == 1 ? sizeof name : 2;
        wr16(o + at, n + 4); wr16(o + at + 2, id); at += 4;
        if (id == 1) memcpy(o + at, name, n); else wr16(o + at, feld[id]);
        at += n;
    }
    return at;
}

/* Paket: +0x1c Gesamtlaenge, +0x20 Kapazitaet, +0x24 Nachricht, +0x28 (u16) benutzte Parameterbytes.
 * Erst alles pruefen, dann aendern: entweder vollstaendig ergaenzt oder unveraendert. */
static int ergaenzen(void *geraet, u8 *paket)
{
    u8 b[96];
    u32 nb = komponente30(b), at, ort[2] = { 0, 0 }, gr[2] = { 0, 0 };
    u8 *n = (u8 *)rd32(paket + 0x24);
    u32 benutzt = *(volatile u16 *)(paket + 0x28), kap = rd32(paket + 0x20), ges = rd32(paket + 0x1c);
    if (!n || n != (u8 *)rd32(paket + 0x18) + 9 || kap > 65535 || ges > kap ||
        benutzt + 9 + 6 + 1 + 4 + nb + 10 + 20 > kap || ges + 4 + nb + 10 + 20 > kap) return -1;
    for (at = 0; at < benutzt; ) {
        if (benutzt - at < 4) return -1;
        u32 g = be16(n + 6 + at), id = be16(n + 8 + at);
        if (g < 4 || g > benutzt - at || id == 30) return -1;
        if (id == 6 || id == 7) {
            if (gr[id - 6] || (g & 1)) return -1;
            for (u32 k = 4; k < g; k += 2)
                if (n[6 + at + k] == ZEILE) return -1;
            ort[id - 6] = at; gr[id - 6] = g;
        }
        at += g;
    }
    if (!gr[0] || !gr[1]) return -1;
    if (blob(geraet, paket, 30, b, nb)) return -1;
    if (*(volatile u16 *)(paket + 0x28) != benutzt + nb + 4) return -1;
    benutzt += nb + 4;
    /* hintere Liste zuerst, damit die vordere Position gueltig bleibt */
    u32 erst = ort[0] > ort[1] ? 0 : 1;
    for (u32 i = 0; i < 2; ++i) {
        u32 k = i ? 1 - erst : erst, ende = ort[k] + gr[k];
        u32 neu = k ? 6 : 4;                    /* Empfang: Status, Manoever, Spuren; Senden: Start, Stopp */
        u8 *p = n + 6;
        memmove(p + ende + neu, p + ende, benutzt - ende);
        wr16(p + ende, k ? 0x5201 : 0x5200);
        wr16(p + ende + 2, k ? 0x5202 : 0x5203);
        if (k) wr16(p + ende + 4, 0x5204);
        wr16(p + ort[k], gr[k] + neu);
        benutzt += neu;
    }
    *(volatile u16 *)(paket + 0x28) = (u16)benutzt;
    *(volatile u32 *)(paket + 0x1c) = ges + nb + 4 + 10;
    return 0;
}

static int ort_huelle(void *geraet, void *paket)
{
    int rc = serie_ort(geraet, paket), err = errno;
    angemeldet = 0;
    /* +0xa4: Zahl der Ablehnungen dieser Verbindung (link_handle_iap2pkt 0x123f4) */
    if (rc >= 0 && !LIES(aus) && !rd32((u8 *)geraet + 0xa4)) {
        u32 g = LIES(generation) + 1;
        if (!g) g = 1;
        SETZE(geraet_jetzt, (u8 *)geraet);
        SETZE(generation, g);
        if (!thread_da) {
            int t = 0;
            thread_da = 1;
            if (pthread_create(&t, 0, arbeiter, 0)) SETZE(aus, 1); else pthread_detach(t);
        }
        if (!LIES(aus)) {
            if (!ergaenzen(geraet, paket)) { angemeldet = g; SETZE(zustand, 1); } else SETZE(zustand, 6);
        }
    }
    errno = err;
    return rc;
}

/* Nur bei exit(). Beim Abstecken beendet MediaHandler mm-ipod mit SIGKILL (NCM_Stop_Driver 0x12dac8), dann bleibt der
 * Strich stehen: Drei Laeufe unter etwa 20 s hintereinander fuehren bis zum Radio-Neustart zum Werksverhalten. Gewollt. */
static u32 eingebaut;
__attribute__((destructor)) static void abbau(void)
{
    if (eingebaut) (void)unlink(NEU);
}

/* ------------------------------------------------ Einbau ------------------------------------------------ */
static int treiber_passt(void)
{
    u32 c = 0, n = 0;
    int fd = open(TREIBER, O_RDONLY), k;
    if (fd < 0) return 0;
    while ((k = read(fd, slotpuffer, sizeof slotpuffer)) > 0 && n <= TREIBER_LEN) {
        c = crc(c, slotpuffer, (u32)k); n += (u32)k;
    }
    close(fd);
    return k == 0 && n == TREIBER_LEN && c == TREIBER_CRC;
}

__attribute__((constructor)) static void einbau(void)
{
    const char *an = getenv("KOMBINAV");
    int err = errno;
    if (!an || an[0] != '1' || an[1]) return;
    void *haupt = dlopen(0, RTLD_LAZY);
    void *log = haupt ? dlsym(haupt, "ipod_log") : 0;
    if (!log || !treiber_passt()) { errno = err; return; }
    void *t = dlopen(TREIBER, RTLD_LAZY | RTLD_GLOBAL);
    u8 *modul = t ? dlsym(t, "ipod_module") : 0;
    if (!modul || ((u32)modul - A_MODUL) & 0xfff) { errno = err; return; }
    u8 *b = modul - A_MODUL;
    struct gruppe *g = (struct gruppe *)(b + A_TABELLE) + ZEILE;
    u32 *ort = (u32 *)(b + A_FUNCS + 22 * 8);
    if (dlsym(t, "iap2_ctrl_msg_table") != b + A_TABELLE || dlsym(t, "ident_info_funcs") != b + A_FUNCS ||
        dlsym(t, "packet_addparam_blob") != b + A_BLOB || dlsym(t, "link_send_raw_message") != b + A_ROH || ort[0] != 0x16 || ort[1] != (u32)(b + A_ORT) ||
        g->name || g->info || g->anzahl || rd32(b + A_LR - 4) != CODE_NAUSGABE ||
        rd32(b + A_EMPFANG) != (u32)(b + A_EMPFANG_ECHT)) { errno = err; return; }
    serie_ort = (int (*)(void *, void *))(b + A_ORT);
    blob = (int (*)(void *, void *, u32, const void *, u32))(b + A_BLOB);
    roh_senden = (int (*)(void *, const void *, u32))(b + A_ROH);
    kn_log = log;
    kn_lr = (u32)(b + A_LR);
    g->name = "Route Guidance";
    g->info = tabelle52;
    g->anzahl = 5;
    __sync_synchronize();
    *(volatile u32 *)(b + A_GOT_LOG) = (u32)log_huelle;
    ort[1] = (u32)ort_huelle;
    empfang_echt = (int (*)(void *))(b + A_EMPFANG_ECHT);
    __sync_synchronize();
    *(volatile u32 *)(b + A_EMPFANG) = (u32)empfang;
    __sync_synchronize();
    eingebaut = 1;
    errno = err;
}
