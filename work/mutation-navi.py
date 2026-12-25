import subprocess,os,shutil
B=os.path.abspath('tools/jdk8/jdk8u514-b01/bin')+os.sep;J='tools/jxe2jar/libs/junit-3.8.2.jar'
S='paket/titel-mod/src/kombimod/navi/'
M=[('Ausgabe.java',"if (pool.getInteger(PROPERTY_WERKSNAVI, 0) != 0) {","if (false) {",'Vorrang beim Zeigen entfernt'),
('Ausgabe.java',"if (serie.getInteger(PROPERTY_WERKSNAVI, 0) != 0) {","if (false) {",'Vorrang im Kontext entfernt'),
('Ausgabe.java',"                s.process(-1);\n            } catch","                s.getFunctionId();\n            } catch",'Rueckbau meldet Werkswerte nicht'),
('Ausgabe.java',"f.set(e[0], ((Kontext) e[2]).serie);","f.get(e[0]);",'Kontext bleibt eingebaut'),
('Kern.java',"if (seit < SENDE_ABSTAND_MS) {","if (false) {",'Sendebremse entfernt'),
('Kern.java',"                            if (aktuell == k) {\n                                Ausgabe.zurueckbauen();\n                                k.offen","                            if (false) {\n                                Ausgabe.zurueckbauen();\n                                k.offen",'Rueckbau in stop() entfernt'),
('Ausgabe.java',"a == null || Kern.beendet()","a == null",'Ersetzen nach stop() weiter aktiv'),
('Kern.java',"marke = waechter.zeigtBeginn(\"navi\", System.currentTimeMillis());","marke = true;",'Absturzmarke nicht geschrieben'),
('Kern.java',"if (gezeigtMs >= BEWAEHRT_MS) {","if (false) {",'Marke bleibt nach 60 s')]
for f,a,b,n in M[int(os.environ.get('AB','0')):]:
    s=open(S+f,encoding='utf8').read();assert s.count(a)==1,n
    shutil.rmtree('work/mut',ignore_errors=True);os.makedirs('work/mut/s');os.makedirs('work/mut/c')
    open('work/mut/s/'+f,'w',encoding='utf8').write(s.replace(a,b))
    subprocess.check_call([B+'javac','-source','1.3','-target','1.2','-nowarn','-encoding','UTF-8','-bootclasspath','work/delphi.jar;work/MIBHMI.jar','-cp','paket/titel-mod/dateien','-d','work/mut/c','work/mut/s/'+f],stderr=subprocess.DEVNULL)
    r=subprocess.run([B+'java','-cp','work/mut/c;work/test-navi;paket/titel-mod/dateien;work/delphi.jar;work/MIBHMI.jar;'+J,'junit.textui.TestRunner','kombimod.navi.NaviEinbauTest'],capture_output=True,text=True)
    print(n,'->',[l[:150] for l in r.stdout.splitlines() if l.startswith(('Tests run','OK')) or l[:1].isdigit() and ') test' in l],flush=True)
