package com.friday.ai;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
final class TeluguOcr {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final Handler main=new Handler(Looper.getMainLooper());
 static void find(Context c,Bitmap image,String target,Consumer<List<Rect>> done,Consumer<String> error){
  worker.execute(()->{TessBaseAPI api=null;try{
   File base=new File(c.getFilesDir(),"telocr"),dir=new File(base,"tessdata");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("OCR storage unavailable");
   File data=new File(dir,"tel.traineddata");
   if(!data.isFile()||data.length()<1000000){File tmp=new File(dir,"tel.tmp");try{
    HttpURLConnection conn=(HttpURLConnection)new URL("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/tel.traineddata").openConnection();conn.setConnectTimeout(15000);conn.setReadTimeout(30000);
    try{if(conn.getResponseCode()!=200)throw new IOException("Telugu model download failed");try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}}finally{conn.disconnect();}
    if(tmp.length()<1000000||!tmp.renameTo(data))throw new IOException("Invalid Telugu OCR model");
   }finally{if(tmp.exists())tmp.delete();}}
   api=new TessBaseAPI();if(!api.init(base.getAbsolutePath(),"tel"))throw new IOException("Telugu OCR initialization failed");
   api.setImage(image);List<Rect> hits=new ArrayList<>();com.googlecode.tesseract.android.ResultIterator it=api.getResultIterator();
   if(it!=null){try{it.begin();do{String word=it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD);Rect box=it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD);if(box!=null&&FridayScreen.norm(word).equals(FridayScreen.norm(target)))hits.add(box);}while(it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD));}finally{it.delete();}}
   main.post(()->done.accept(hits));
  }catch(Exception e){main.post(()->error.accept("Telugu OCR unavailable: "+e.getMessage()));}finally{if(api!=null)api.end();}});
 }
}