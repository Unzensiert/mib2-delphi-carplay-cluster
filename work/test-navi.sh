cd "$(dirname "$0")/.."
B=tools/jdk8/jdk8u514-b01/bin; J=tools/jxe2jar/libs/junit-3.8.2.jar
rm -rf work/test-navi; mkdir -p work/test-navi
CP="paket/titel-mod/dateien;work/delphi.jar;work/MIBHMI.jar;$J"
$B/javac.exe -nowarn -encoding UTF-8 -cp "$CP" -d work/test-navi $(find paket/titel-mod/test -name '*.java') || { echo UEBERSETZUNGSFEHLER; exit 1; }
for t in ${@:-kombimod.titel.TextTest kombimod.titel.EinbauTest kombimod.WaechterTest kombimod.UhrTest kombimod.navi.NaviUhrTest kombimod.anruf.AnrufTest kombimod.navi.RouteTest kombimod.navi.NaviEinbauTest}; do echo "== $t"; timeout 600 $B/java.exe -Xverify:all -cp "work/test-navi;$CP" junit.textui.TestRunner $t 2>&1 | tail -40; done
