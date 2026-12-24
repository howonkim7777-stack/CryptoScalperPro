from pathlib import Path
import sys,shutil
src=Path(sys.argv[1]);out=Path(sys.argv[2])
for mod,names in [('sp',['v071','alerts125','quant_ui_common']),('sb',['swing_blue_v09','sb_alerts','quant_ui_common'])]:
    dest=out/mod
    if dest.exists():shutil.rmtree(dest)
    shutil.copytree(src/mod,dest)
    f=dest/'app/src/main/java/com/scalper/pro/MainActivity.java'
    s=f.read_text()
    start=s.index(' void records(){')
    pos=s.index('btn(ex,',start)
    s=s[:pos]+'btn(ex,"QL 전체 이관 백업",()->exportQLFull());'+s[pos:]
    method=''' void exportQLFull(){try {
    SharedPreferences primary=getSharedPreferences("'''+names[0]+'''",0);
    JSONObject st=Upgrade122.state(primary);
    if(st.optBoolean("running")&&!st.optBoolean("systemStopped")){Toast.makeText(this,"QL 이관 전 엔진 완전 정지 후 다시 시도하세요",Toast.LENGTH_LONG).show();return;}
    JSONObject groups=new JSONObject();
    synchronized(Upgrade122.class){for(String name:new String[]{'''+','.join('"'+n+'"' for n in names)+'''}){JSONObject obj=new JSONObject();for(Map.Entry<String,?> en:getSharedPreferences(name,0).getAll().entrySet()){Object v=en.getValue();String type=v instanceof Boolean?"b":v instanceof Integer?"i":v instanceof Long?"l":v instanceof Float?"f":v instanceof String?"s":v instanceof Set?"a":"";if(type.isEmpty())throw new IOException("지원하지 않는 설정");obj.put(en.getKey(),new JSONObject().put("type",type).put("value",v instanceof Set?new JSONArray((Set<?>)v):v));}groups.put(name,obj);}}
    exportPayload=new JSONObject().put("format","QL_FULL_PREFS_1").put("module","'''+mod.upper()+'''").put("time",System.currentTimeMillis()).put("groups",groups).toString(2);
    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"QL_'''+mod.upper()+'''_FULL_"+System.currentTimeMillis()+".json");startActivityForResult(i,122);
    }catch(Exception e){Toast.makeText(this,"QL 전체 백업 실패: "+e.getMessage(),Toast.LENGTH_LONG).show();}}
'''
    s=s.replace(' String exportPayload="";',method+' String exportPayload="";')
    f.write_text(s)
    # Same application ID, version code and original signature, optional export-only update.
    gradle=dest/'app/build.gradle'
    text=gradle.read_text();text=text.replace("versionName '0.85.128'","versionName '0.85.128-QL-export'").replace("versionName '0.9'","versionName '0.9-QL-export'")
    gradle.write_text(text)

# Optional CL exporter retains serialized engine and in-app alert/UI preference groups.
mod='cl';dest=out/mod
if dest.exists():shutil.rmtree(dest)
shutil.copytree(src/mod,dest)
java=dest/'app/src/main/java/com/crosslab/swingauto'
shutil.copy2(Path(__file__).parent/'overlay/java/com/crosslab/swingauto/ClTransfer.java',java/'ClTransfer.java')
f=java/'MainActivity.java';s=f.read_text()
s=s.replace('action(c,"전체 계좌·설정 백업",','action(c,"QL 전체 이관 백업",()->{if(PaperService.active||e.settings.live)Toast.makeText(this,"엔진 완전 정지 후 이관",Toast.LENGTH_LONG).show();else fileIntent(976,true,"QL_CL_FULL_"+System.currentTimeMillis()+".qlclstate","application/octet-stream");});action(c,"전체 계좌·설정 백업",',1)
s=s.replace('if(request==RC_BACKUP||request==RC_RESTORE||request==RC_IMPORT){','if(request==976){try(OutputStream out=getContentResolver().openOutputStream(u)){ClTransfer.write(this,e,out);}catch(Exception ex){Toast.makeText(this,"백업 실패: "+ex.getMessage(),Toast.LENGTH_LONG).show();}return;}\n  if(request==RC_BACKUP||request==RC_RESTORE||request==RC_IMPORT){',1)
f.write_text(s)
