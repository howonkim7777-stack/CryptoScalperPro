package android.util;
import java.io.*;
public class AtomicFile {private final File f;public AtomicFile(File f){this.f=f;}public File getBaseFile(){return f;}public FileInputStream openRead()throws IOException{return new FileInputStream(f);}public FileOutputStream startWrite()throws IOException{return new FileOutputStream(f);}public void finishWrite(FileOutputStream o)throws IOException{o.close();}public void failWrite(FileOutputStream o){try{o.close();}catch(IOException ignored){}}}
