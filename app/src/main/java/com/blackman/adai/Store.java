package com.blackman.adai;
import android.content.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
final class Store {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("adai",0);}
 static synchronized void log(Context c,String s){try{File f=new File(c.getFilesDir(),"events.log");if(f.length()>256000){File old=new File(c.getFilesDir(),"events.old.log");old.delete();f.renameTo(old);}try(FileWriter w=new FileWriter(f,true)){w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US).format(new Date())+" | "+s+"\n");}}catch(IOException ignored){}}
 static synchronized String read(Context c){File f=new File(c.getFilesDir(),"events.log");if(!f.exists())return "Henüz log yok.";try{return new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);}catch(IOException e){return "Log okunamadı.";}}
 static void increment(Context c,String key){SharedPreferences p=prefs(c);p.edit().putInt(key,p.getInt(key,0)+1).apply();}
}
