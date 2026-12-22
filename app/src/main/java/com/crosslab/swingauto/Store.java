package com.crosslab.swingauto;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import android.content.ContentValues;
import java.io.*;

final class Store extends SQLiteOpenHelper {
 private static Store self;private static Engine model;
 static synchronized Store get(Context c){if(self==null)self=new Store(c.getApplicationContext());return self;}
 static synchronized Engine model(Context c){if(model==null)model=get(c).load();return model;}
 static synchronized void replace(Context c,Engine next){get(c).save(next);model=next;}
 private Store(Context c){super(c,"crosslab_swing_v1.db",null,2);}
 public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE state(id INTEGER PRIMARY KEY, version INTEGER NOT NULL, payload BLOB NOT NULL, updated INTEGER NOT NULL)");db.execSQL("CREATE TABLE state_chunk(seq INTEGER PRIMARY KEY,payload BLOB NOT NULL)");}
 public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){if(oldVersion<2)db.execSQL("CREATE TABLE IF NOT EXISTS state_chunk(seq INTEGER PRIMARY KEY,payload BLOB NOT NULL)");}
 Engine load(){
  try(Cursor chunks=getReadableDatabase().rawQuery("SELECT payload FROM state_chunk ORDER BY seq",null)){if(chunks.getCount()>0){ByteArrayOutputStream bytes=new ByteArrayOutputStream();while(chunks.moveToNext())bytes.write(chunks.getBlob(0));try(ObjectInputStream in=new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))){Engine e=(Engine)in.readObject();e.running=false;e.status="저장 기록 복구";return e;}}}
  catch(Exception ex){throw new IllegalStateException("분할 기록 복구 실패",ex);}
  try(Cursor c=getReadableDatabase().rawQuery("SELECT payload FROM state WHERE id=1",null)){
   if(c.moveToFirst())try(ObjectInputStream in=new ObjectInputStream(new ByteArrayInputStream(c.getBlob(0)))){Engine e=(Engine)in.readObject();e.running=false;e.status="저장 기록 복구";return e;}
  }catch(Exception ex){throw new IllegalStateException("기록 복구 실패. 데이터 보존을 위해 초기화하지 않았습니다.",ex);}
  return new Engine();
 }
 void save(Engine e){
  synchronized(e){try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(ObjectOutputStream o=new ObjectOutputStream(bytes)){o.writeObject(e);}
   SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{db.delete("state_chunk",null,null);byte[] raw=bytes.toByteArray();for(int i=0,seq=0;i<raw.length;i+=262144,seq++){ContentValues v=new ContentValues();v.put("seq",seq);v.put("payload",java.util.Arrays.copyOfRange(raw,i,Math.min(raw.length,i+262144)));db.insertOrThrow("state_chunk",null,v);}db.setTransactionSuccessful();}finally{db.endTransaction();}
  }catch(Exception x){throw new IllegalStateException("저장 실패",x);}}
 }
}
