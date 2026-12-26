package kombimod.navi;

import de.vw.mib.bap.functions.BAPFunctionController;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.IntegerIterator;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.StringIterator;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;

/**
 * Die Spurfunktion der Serie (24) liest hier statt der Werksliste 742 die Spuren von CarPlay (oder der Testschau) und
 * erledigt den Austausch mit dem Kombi selbst. Fuehrt die Werksnavigation (732), gilt sofort wieder alles vom Werk.
 */
final class SpurKontext extends Kontext {
    private static final int LISTE = 742;
    private static final int SCHALTER = 731;
    /** Zur Empfehlung addiert: Spur als Art 0, Beschreibung 15 statt Art 1, Beschreibung 0. Projekte machen es verschieden. */
    static final int ANDERE_ART = 16;
    /** Je Spur {Richtung, Nebenrichtung oder -1, Empfehlung 0..2 (+ ANDERE_ART)}, hintereinander. */
    int[] spuren = new int[0];

    SpurKontext(BAPStageContext serie) {
        super(serie);
    }

    private boolean eigene() {
        return spuren.length > 0 && serie.getInteger(Ausgabe.PROPERTY_WERKSNAVI, 0) == 0;
    }

    public PropertyListener getPropertyListener(BAPFunctionController controller) {
        return serie.getPropertyListener(controller);
    }

    public int getInteger(int id, int def) {
        return id == Ausgabe.PROPERTY_WERKSNAVI && eigene() ? 1 : serie.getInteger(id, def);
    }

    public boolean getBoolean(int id, boolean def) {
        return id == SCHALTER && eigene() || serie.getBoolean(id, def);
    }

    public IntegerIterator getIntegerListIterator(int liste, int spalte) {
        return liste == LISTE && eigene() ? new Zahlen(spuren, spalte) : serie.getIntegerListIterator(liste, spalte);
    }

    public StringIterator getStringListIterator(int liste, int spalte) {
        return liste == LISTE && eigene() ? new Texte(spuren) : serie.getStringListIterator(liste, spalte);
    }

    /** Spalten: 0 Richtung, 2 Art, 3/4 Linie links/rechts (1 durchgezogen, 2 gestrichelt), 5 Beschreibung, 6 Empfehlung. */
    private static final class Zahlen extends IntegerIterator {
        private final int[] s;
        private final int spalte;
        private int i;

        Zahlen(int[] s, int spalte) {
            this.s = s;
            this.spalte = spalte;
        }

        public int size() {
            return s.length / 3;
        }

        public boolean hasNext() {
            return i < size();
        }

        public int nextInteger() {
            int k = i++;
            switch (spalte) {
                case 0:
                    return s[k * 3];
                case 2:
                    return s[k * 3 + 2] >= ANDERE_ART ? 0 : 1;
                case 3:
                    return k == 0 ? 1 : 2;
                case 4:
                    return k == size() - 1 ? 1 : 2;
                case 5:
                    return s[k * 3 + 2] >= ANDERE_ART ? 15 : 0;
                case 6:
                    return s[k * 3 + 2] % ANDERE_ART;
                default:
                    return 0;
            }
        }
    }

    private static final class Texte extends StringIterator {
        private final int[] s;
        private int i;

        Texte(int[] s) {
            this.s = s;
        }

        public int size() {
            return s.length / 3;
        }

        public boolean hasNext() {
            return i < size();
        }

        public String nextString() {
            int n = s[i++ * 3 + 1];
            return n < 0 ? "" : String.valueOf((char) n);
        }
    }
}
