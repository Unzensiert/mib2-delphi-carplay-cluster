package kombimod.navi;
import java.io.*;
/** Ganze Kette Teil 2: Ringdateien aus kette.py mit dem echten Java-Modul lesen und gegen erwartet.txt pruefen. */
public class Kette {
    public static void main(String[] a) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(a[0] + "/erwartet.txt"), "UTF-8"));
        File ring = new File(a[0], "aktuell.ring"); Ringleser l = new Ringleser(ring.getPath()); Route route = new Route(); route.quelle = l;
        PrintStream o = new PrintStream(System.out, true, "UTF-8"); String e; int n = 0, f = 0; long uhr = 0;
        while ((e = r.readLine()) != null) {
            n++; byte[] b = null;
            File q = new File(a[0] + (n < 10 ? "/0" : "/") + n + ".ring"); b = new byte[(int) q.length()];
            DataInputStream d = new DataInputStream(new FileInputStream(q)); d.readFully(b); d.close();
            FileOutputStream w = new FileOutputStream(ring); w.write(b); w.close();
            uhr += 1000; boolean ok = l.lesen(route, uhr); Anzeige z = ok ? Anzeige.von(route.stand(uhr)) : null;
            String ist = z == null ? "null" : z.element + "," + z.richtung + "," + z.meter + "," + z.text;
            if (!ist.equals(e)) f++;
            o.println((ist.equals(e) ? "OK     " : "FEHLER ") + ist + (ist.equals(e) ? "" : "   erwartet " + e) + "  (Zustand " + l.zustand + ")");
        }
        o.println("Fehler: " + f); System.exit(f);
    }
}
