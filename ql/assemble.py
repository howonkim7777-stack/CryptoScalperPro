import pathlib as P, shutil, re, sys
root=P.Path(sys.argv[1]); out=P.Path(sys.argv[2]); overlay=P.Path(__file__).parent/'overlay'
if out.exists(): shutil.rmtree(out)
(out/'app/src/main').mkdir(parents=True)
dst=out/'app/src/main'
shutil.copytree(overlay,dst,dirs_exist_ok=True)
for mod,pkg,service,alert in [('sp','com.quantlab.sp','AnalysisService','TradeAlerts125'),('sb','com.quantlab.sb','AnalysisService','SwingAlerts'),('cl','com.crosslab.swingauto','PaperService','Alerts')]:
    source=root/mod/'app/src/main'
    original='com.scalper.pro' if mod!='cl' else pkg
    java=source/'java'/P.Path(original.replace('.','/'))
    dest=dst/'java'/P.Path(pkg.replace('.','/')); dest.mkdir(parents=True,exist_ok=True)
    res=source/'res'
    # Full resource namespace isolation. Raw SB/CL audio names are already globally unique.
    names={}
    for p in res.rglob('*'):
        if p.is_file() and not p.parent.name.startswith('values') and not p.parent.name.startswith('raw'):
            key=(p.parent.name.split('-')[0],p.stem)
            names[key]=mod+'_'+p.stem
    for p in res.rglob('*'):
        if not p.is_file() or p.parent.name.startswith('values'): continue
        folder=dst/'res'/p.parent.name;folder.mkdir(parents=True,exist_ok=True)
        stem=names.get((p.parent.name.split('-')[0],p.stem),p.stem)
        target=folder/(stem+p.suffix)
        if p.suffix=='.xml':
            s=p.read_text()
            for (typ,old),new in names.items(): s=re.sub(r'@'+typ+'/'+re.escape(old)+r'\b','@'+typ+'/'+new,s)
            target.write_text(s)
        else: shutil.copy2(p,target)
    for f in java.glob('*.java'):
        s=f.read_text().replace(original,pkg)
        # Do not import R into pure core classes (standalone regression builds).
        if re.search(r'\bR\.',s): s=s.replace('package '+pkg+';','package '+pkg+';\nimport com.quantlab.paper.R;')
        for (typ,old),new in names.items(): s=re.sub(r'(?<!android\.)\bR\.'+typ+r'\.'+re.escape(old)+r'\b','R.'+typ+'.'+new,s)
        if mod!='cl':
            s=re.sub(r'getSharedPreferences\(',f'getSharedPreferences("{mod}_"+',s)
            s=re.sub(r'\b(\w+)\.getFilesDir\(\)',rf'com.quantlab.paper.LabRuntime.dir(\1,"{mod}")',s)
            s=re.sub(r'(?<![.\w])getFilesDir\(\)',f'com.quantlab.paper.LabRuntime.dir(this,"{mod}")',s)
        if mod=='sb': s=s.replace('BuildConfig.BUILD_NUMBER','"139"')
        # The only foreground service is QL; all three workers remain their original service loops.
        s=re.sub(r'\b(\w+)\.startForegroundService\(([^;]+)\);',r'com.quantlab.paper.LabRuntime.request(\1,\2);',s)
        s=re.sub(r'(?<![.\w])startForegroundService\(([^;]+)\);',r'com.quantlab.paper.LabRuntime.request(this,\1);',s)
        if f.stem==service:
            s=re.sub(r'\bstartForeground\([^;]+\);','com.quantlab.paper.LabRuntime.workerUp(this);',s)
            s=re.sub(r'\bstopForeground\([^;]+\);','',s)
            s=s.replace('super.onDestroy();','com.quantlab.paper.LabRuntime.workerDown(this);super.onDestroy();')
            s=s.replace('return START_STICKY;','return START_NOT_STICKY;')
            if mod=='cl':
                s=s.replace('private void flush() {','private void flush() {\n  if(stop)return;')
                s=s.replace('globalReady=all&&server>0;pulse();','if(stop)break;globalReady=all&&server>0;pulse();')
            # CL would otherwise create another persistent notification.
            s=s.replace('if(Alerts.permitted(this))getSystemService(NotificationManager.class).notify(Alerts.STATUS_ID,Alerts.status(this,e.status));','')
        # Record closed trade metadata only; never change entry/exit decisions.
        if mod in ('sp','sb') and f.stem=='AnalysisService':
            anchor='t.put("roe",net/margin);'
            assert s.count(anchor)==1,(mod,'trade metadata hook')
            s=s.replace(anchor,anchor+'t.put("margin",margin);t.put("entryLeverage",p.optInt("entryLeverage",0));')
        if f.stem==alert:
            s=re.sub(r'getNotificationChannel\(([^)]+)\)',rf'getNotificationChannel("{mod}_"+\1)',s)
            s=re.sub(r'new NotificationChannel\(([^,]+),([^,]+),',rf'new NotificationChannel("{mod}_"+\1,"{mod.upper()} · "+\2,',s)
            s=re.sub(r'new Notification.Builder\(c,([^)]*)\)',rf'new Notification.Builder(c,"{mod}_"+\1)',s)
            s=s.replace('Settings.EXTRA_CHANNEL_ID,id)',f'Settings.EXTRA_CHANNEL_ID,id==null?null:"{mod}_"+id)')
            s=s.replace('Settings.EXTRA_CHANNEL_ID,channel)',f'Settings.EXTRA_CHANNEL_ID,"{mod}_"+channel)')
            s=s.replace('nm.notify(tag,125,n)',f'nm.notify("{mod}:"+tag,125,n)')
            s=s.replace('nm.notify(tag,103,n)',f'nm.notify("{mod}:"+tag,103,n)')
        if f.stem=='BinanceNetwork':
            # Leave retry/backoff/size/error and all parsing logic intact.
            start=s.index('    c=(HttpURLConnection)new URL')
            end=s.index('    if(status!=200)',start)
            timeout='priceRequest?5000:7000,priceRequest?6000:9000' if mod=='sb' else '7000,9000'
            s=s[:start]+f'    com.quantlab.paper.MarketHub.Response q=com.quantlab.paper.MarketHub.request(path,{timeout});\n    int status=q.status;\n'+s[end:]
            s=s.replace('c.getHeaderField("Retry-After")','q.retryAfter')
            start=s.index('    ByteArrayOutputStream b=new ByteArrayOutputStream();')
            end=s.index('    if(result.isEmpty())',start)
            s=s[:start]+'    if(q.bytes>1024*1024)throw new IOException("API 응답 크기 초과");\n    String result=q.body;\n'+s[end:]
        if f.stem=='MarketClient':
            start=s.index('  HttpURLConnection c=')
            end=s.index('\n }',start)
            s=s[:start]+'''  com.quantlab.paper.MarketHub.Response q=com.quantlab.paper.MarketHub.request(path,9000,12000);
  if(q.status!=200)throw new IOException("Binance HTTP "+q.status);
  return q.body;'''+s[end:]
        if f.stem=='MainActivity':
            if mod=='sp':
                s=s.replace('load();createChannel();','load();if(getIntent().getBooleanExtra("ql_settings",false))page="설정";createChannel();')
                s=s.replace('p.edit().putBoolean(Upgrade122.P+"bypass",on).apply();if(on)p.edit().putBoolean("networkSafetyPause",false).apply();','com.quantlab.paper.LabRuntime.setBypass(this,on);')
            if mod=='sb':
                s=s.replace('loadUi131();createChannel();','loadUi131();if(getIntent().getBooleanExtra("ql_settings",false))page="설정";createChannel();')
                s=s.replace('p.edit().putBoolean(Upgrade122.P+"bypass",on).apply();if(on)p.edit().putBoolean("networkSafetyPause",false).apply();','com.quantlab.paper.LabRuntime.setBypass(this,on);')
                s=s.replace('x->pref.edit().putBoolean("v122_bypass",x).apply()','x->com.quantlab.paper.LabRuntime.setBypass(this,x)')
            if mod=='cl':
                s=s.replace('super.onCreate(b);getWindow()','super.onCreate(b);if(getIntent().getBooleanExtra("ql_settings",false))page=5;getWindow()',1)
                s=s.replace('x->z.bypass=x','x->com.quantlab.paper.LabRuntime.setBypass(this,x)')
        if mod=='sp' and f.stem=='RestoreActivity':
            s=s.replace('Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK','Intent.FLAG_ACTIVITY_CLEAR_TOP')
        (dest/f.name).write_text(s)
# Keep pure original algorithms byte-identical for CL, and package-only changes for SP/SB.
for m, p, classes in [('sp','com.quantlab.sp',['Ema2099']),('sb','com.quantlab.sb',['L2Signal','SwingSignal','SwingRisk','SwingRiskLedger']),('cl','com.crosslab.swingauto',['Engine','StateTransfer','ResearchStats'])]:
    orig='com.scalper.pro' if m!='cl' else p
    for cls in classes:
        f=cls+'.java'
        before=(root/m/'app/src/main/java'/orig.replace('.','/')/f).read_text()
        after=(dst/'java'/p.replace('.','/')/f).read_text()
        assert before.replace(orig,p)==after,(m,f)
        print('UNCHANGED STRATEGY/STATE',m,f)
from upgrade103 import apply as apply103
apply103(dst)
(out/'build.gradle').write_text("plugins { id 'com.android.application' version '8.7.3' apply false }\n")
(out/'settings.gradle').write_text((root/'sp/settings.gradle').read_text().replace('CryptoScalperPro','QuantTradingLab'))
(out/'gradle.properties').write_text((root/'sp/gradle.properties').read_text())
(out/'app/build.gradle').write_text("""plugins { id 'com.android.application' }
android {
 namespace 'com.quantlab.paper'
 compileSdk 35
 defaultConfig { applicationId 'com.quantlab.tradinglab.paper'; minSdk 26; targetSdk 35; versionCode 103; versionName '1.0.103' }
 compileOptions { sourceCompatibility JavaVersion.VERSION_17; targetCompatibility JavaVersion.VERSION_17 }
}
""")
