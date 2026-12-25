package kombimod.titel;

import java.util.Random;

import junit.framework.TestCase;

/** Unit- und Fuzz-Tests der reinen Textfunktionen (laeuft auf dem PC). */
public class TextTest extends TestCase {

    private static void pruefeSauber(String r, int max) {
        assertNotNull(r);
        assertTrue("zu lang: " + Text.utf8Laenge(r), Text.utf8Laenge(r) <= max);
        for (int i = 0; i < r.length(); i++) {
            char c = r.charAt(i);
            assertTrue("Steuerzeichen", c >= 0x20 && c != 0x7F);
            assertTrue(c != 0xE009 && c != 0x2028 && c != 0x2029 && c != 0xFEFF);
            assertFalse("Surrogat", c >= 0xD800 && c <= 0xDFFF);
            assertFalse("Symbol " + Integer.toHexString(c), Text.symbol(c));
        }
        assertEquals(r, r.trim());
        assertTrue(r.indexOf("  ") < 0);
    }

    public void testEinfach() {
        assertEquals("Hello", Text.sauber("Hello", 72));
        assertEquals("", Text.sauber(null, 72));
        assertEquals("", Text.sauber("   ", 72));
        assertEquals("a b", Text.sauber("  a \t\n b  ", 72));
        assertEquals("", Text.sauber("abc", 0));
    }

    public void testUmlauteUndKappung() {
        String s = "Grüße aus München – Ärger über Öl";
        assertEquals(s, Text.sauber(s, 72));
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < 100; i++) {
            b.append('ä');
        }
        String r = Text.sauber(b.toString(), 72);
        assertEquals(36, r.length());
        assertEquals(72, Text.utf8Laenge(r));
        r = Text.sauber(b.toString(), 71);
        assertEquals(35, r.length());
    }

    public void testEmojiUndSurrogate() {
        assertEquals("Song", Text.sauber("\uD83C\uDFB5 Song \uD83C\uDFB6", 72));
        assertEquals("a b", Text.sauber("a\uD83C\uDFB5b", 72));
        assertEquals("a b", Text.sauber("a \uD83C\uDFB5 \uD83C\uDFB6 b", 72));
        assertEquals("ab", Text.sauber("a\uD83Cb", 72));
        assertEquals("ab", Text.sauber("a\uDFB5b", 72));
        assertEquals("a", Text.sauber("a\uD83C", 72));
        assertEquals("abc", Text.sauber("abc\uD83C\uDFB5", 5));
    }

    public void testSymboleDerBmp() {
        /* Rand jedes gefilterten Bereichs. */
        char[] weg = {0x200B, 0x200D, 0x200F, 0x202A, 0x202E, 0x2060, 0x206F, 0x20E3, 0x231A, 0x23F0, 0x2600, 0x2764,
            0x27BF, 0x2B00, 0x2B50, 0x2BFF, 0xFE00, 0xFE0F, 0xE000, 0xE009, 0xF8FF};
        for (int i = 0; i < weg.length; i++) {
            assertEquals(Integer.toHexString(weg[i]), "a b", Text.sauber("a" + weg[i] + "b", 72));
            assertEquals("", Text.sauber(" " + weg[i] + weg[i], 72));
        }
        assertEquals("Mama", Text.sauber("\u2764\uFE0FMama\u2764\uFE0F\uD83D\uDC68\u200D\uD83D\uDC69", 99));
        assertEquals("1 2", Text.sauber("1\uFE0F\u20E32\uFE0F\u20E3", 72));
        /* Rufnummern: iOS umrahmt sie mit unsichtbaren Richtungszeichen. */
        assertEquals("+49 170 1", Text.sauber("\u202A+49\u00A0170 1\u202C", 40));
        /* Schrift bleibt. */
        String s = "Žluťoučký Señor Ærø Straße Привет Ελλάδα – „x“ … € № שלום 東京";
        assertEquals(s, Text.sauber(s, 200));
    }

    public void testSteuerzeichenUndKuerzungszeichen() {
        assertEquals("a b", Text.sauber("a\u0000b", 72));
        assertEquals("a b", Text.sauber("a\uE009b", 72));
        assertEquals("a b", Text.sauber("a\u2028b", 72));
        assertEquals("ab", Text.sauber("\uFEFFab", 72));
    }

    public void testFuzzSauber() {
        Random r = new Random(42);
        for (int n = 0; n < 20000; n++) {
            int len = r.nextInt(n % 100 == 0 ? 6000 : 120);
            char[] c = new char[len];
            for (int i = 0; i < len; i++) {
                int art = r.nextInt(6);
                c[i] = (char) (art == 0 ? r.nextInt(0x20) : art == 1 ? 0xD800 + r.nextInt(0x800)
                    : art == 2 ? r.nextInt(0x10000) : art == 3 ? ' ' : 0x20 + r.nextInt(0x60));
            }
            int max = r.nextInt(100) - 5;
            String out = Text.sauber(new String(c), max);
            pruefeSauber(out, Math.max(max, 0));
        }
    }

    public void testPps() {
        String[] w = Text.pps("@nowplaying\nMediaItemTitle::Song A\nMediaItemArtist::Artist\n"
            + "MediaItemAlbumTitle::Album\nPlaybackStatus:n:1\n");
        assertEquals("Song A", w[0]);
        assertEquals("Artist", w[1]);
        assertEquals("Album", w[2]);
        assertEquals("1", w[3]);
        w = Text.pps("@nowplaying\nMediaItemTitle::Mit: Doppelpunkt\n");
        assertEquals("Mit: Doppelpunkt", w[0]);
        assertEquals("", w[1]);
        assertNull(Text.pps("@nowplaying\nPlaybackStatus:n:1\n"));
        assertNull(Text.pps(""));
        assertNull(Text.pps(null));
        assertNull(Text.pps("MediaItemTitle"));
        w = Text.pps("@nowplaying\nMediaItemTitle:json:{\"x\":1}\nMediaItemTitle::B");
        assertEquals("B", w[0]);
        StringBuffer gross = new StringBuffer("MediaItemTitle::");
        while (gross.length() <= Text.PPS_MAX) {
            gross.append("xxxxxxxxxx");
        }
        assertNull(Text.pps(gross.toString()));
    }

    public void testFuzzPps() {
        Random r = new Random(7);
        String[] teile = {"MediaItemTitle", "MediaItemArtist", ":", "::", ":n:", "\n", "@nowplaying", "x", "\u00e4",
            "PlaybackStatus", "\r", "\u0000", "\uD83C"};
        for (int n = 0; n < 20000; n++) {
            StringBuffer b = new StringBuffer();
            int k = r.nextInt(40);
            for (int i = 0; i < k; i++) {
                b.append(teile[r.nextInt(teile.length)]);
            }
            String[] w = Text.pps(b.toString());
            if (w != null) {
                assertEquals(4, w.length);
                for (int i = 0; i < 4; i++) {
                    assertNotNull(w[i]);
                }
                Spur s = Spur.von(w[0], w[1], w[2]);
                if (s != null) {
                    pruefeSauber(s.titel, Text.MAX_BYTES);
                    pruefeSauber(s.interpret, Text.MAX_BYTES);
                    pruefeSauber(s.album, Text.MAX_BYTES);
                }
            }
        }
    }

    public void testSpur() {
        assertNull(Spur.von(null, "a", "b"));
        assertNull(Spur.von("  ", "a", "b"));
        assertNull("nur Emojis: Werksanzeige bleibt", Spur.von("\uD83C\uDFB5\u2764\uFE0F", "a", "b"));
        Spur s = Spur.von("T", null, null);
        assertEquals("", s.interpret);
        assertTrue(s.gleich(Spur.von("T", "", "")));
        assertFalse(s.gleich(Spur.von("T", "x", "")));
        assertFalse(s.gleich(null));
    }
}
