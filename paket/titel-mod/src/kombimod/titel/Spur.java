package kombimod.titel;

/**
 * Der aktuelle CarPlay-Titel, unveraenderlich und schon gesaeubert. Ersetzt wird immer das ganze
 * Objekt (volatile Referenz), daher kein Sperren noetig.
 */
final class Spur {
    final String titel;
    final String interpret;
    final String album;

    private Spur(String titel, String interpret, String album) {
        this.titel = titel;
        this.interpret = interpret;
        this.album = album;
    }

    /** null, wenn kein Titel uebrig bleibt. */
    static Spur von(String titel, String interpret, String album) {
        String t = Text.sauber(titel, Text.MAX_BYTES);
        if (t.length() == 0) {
            return null;
        }
        return new Spur(t, Text.sauber(interpret, Text.MAX_BYTES), Text.sauber(album, Text.MAX_BYTES));
    }

    boolean gleich(Spur o) {
        return o != null && titel.equals(o.titel) && interpret.equals(o.interpret) && album.equals(o.album);
    }
}
