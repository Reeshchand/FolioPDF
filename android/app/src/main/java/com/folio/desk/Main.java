package com.folio.desk;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.view.*;
import android.webkit.*;
import android.util.Base64;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class Main extends Activity {
 private static final String ORIGIN="https://appassets.androidplatform.net", HOME=ORIGIN+"/index.html";
 private static final int OPEN=18,SAVE=19,MAX=80*1024*1024;
 private final ExecutorService work=Executors.newSingleThreadExecutor();
 private final Semaphore flow=new Semaphore(0);
 private WebView browser;
 private Gemini gemini;
 private boolean ready;
 private WebMessagePort port;
 private int pending;
 private OutputStream output;
 private int written,expected;
 private volatile boolean gone;
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  gemini = new Gemini(this, this::reply);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  WebView.setWebContentsDebuggingEnabled(false);
  android.widget.FrameLayout frame=new android.widget.FrameLayout(this);
  browser=new WebView(this);frame.addView(browser);setContentView(frame);
  frame.setOnApplyWindowInsetsListener((v,i)->{
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets pad=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
    v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
    return WindowInsets.CONSUMED;
   }return i;
  });
  WebSettings s=browser.getSettings();
  s.setJavaScriptEnabled(true);s.setDomStorageEnabled(false);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
  s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
  s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setBlockNetworkLoads(true);
  s.setGeolocationEnabled(false);s.setCacheMode(WebSettings.LOAD_NO_CACHE);s.setJavaScriptCanOpenWindowsAutomatically(false);
  CookieManager.getInstance().setAcceptCookie(false);
  browser.setWebViewClient(new WebViewClient(){
   @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){
    try{
     if(HOME.equals(request.getUrl().toString())&&request.isForMainFrame()&&request.getMethod().equals("GET"))
      return new WebResourceResponse("text/html","utf-8",getAssets().open("index.html"));
    }catch(IOException ignored){}
    return new WebResourceResponse("text/plain","utf-8",403,"Denied",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
   }
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
   @Override public void onPageFinished(WebView v,String url){
    if(!HOME.equals(url)||port!=null||gone)return;
    WebMessagePort[] pair=v.createWebMessageChannel();port=pair[0];
    port.setWebMessageCallback(new WebMessagePort.WebMessageCallback(){
     @Override public void onMessage(WebMessagePort p,WebMessage m){receive(m.getData());}
    });
    v.postWebMessage(new WebMessage("folio-files",new WebMessagePort[]{pair[1]}),Uri.parse(ORIGIN));
   }
  });
  if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::handleBack);
  browser.loadUrl(HOME);
 }
 private void handleBack(){
  browser.evaluateJavascript("typeof folioBack==='function' && folioBack()",v->{if(!"true".equals(v))finish();});
 }
 @Override public void onBackPressed(){handleBack();}
 private void reply(String data){runOnUiThread(()->{if(!gone&&port!=null)port.postMessage(new WebMessage(data));});}
 private void error(){pending=0;reply("error");}
 private void receive(String msg){
  if(msg==null||gone||msg.length()>150000||!HOME.equals(browser.getUrl()))return;
  if(msg.startsWith("ai:")){gemini.receive(msg);return;}
  if(msg.startsWith("copy:")){
   getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
    android.content.ClipData.newPlainText("Folio answer",msg.substring(5)));
   return;
  }
  if(msg.startsWith("share:")){
   try{
    Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain");
    share.putExtra(Intent.EXTRA_TEXT,msg.substring(6));
    startActivity(Intent.createChooser(share,"Share selected text"));
   }catch(Exception e){reply("shareError");}
   return;
  }
  if(msg.equals("ready")&&!ready){
   ready=true;
   Intent incoming=getIntent();
   String action=incoming.getAction();
   if(!Intent.ACTION_VIEW.equals(action)&&!Intent.ACTION_SEND.equals(action))return;
   reply("incoming");
   try{
    Uri uri=Intent.ACTION_VIEW.equals(action)?incoming.getData():incoming.getParcelableExtra(Intent.EXTRA_STREAM);
    if(!valid(uri)||!"application/pdf".equals(incoming.getType())||
       (incoming.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0){error();return;}
    pending=OPEN;
    ArrayList<Uri> files=new ArrayList<>();files.add(uri);
    work.execute(()->read(files));
   }catch(Exception e){error();}
   return;
  }
  if(msg.equals("ack")&&pending==OPEN){if(flow.availablePermits()==0)flow.release();return;}
  if(pending==SAVE&&output!=null){
   if(msg.equals("end")||msg.startsWith("chunk:")){
    OutputStream dest=output;output=null;
    work.execute(()->{
     try{
      if(msg.equals("end")){
       dest.close();if(written!=expected)throw new IOException();
       runOnUiThread(()->{pending=0;reply("saved");});
      }else{
       byte[] part=Base64.decode(msg.substring(6),Base64.NO_WRAP);
       if(part.length==0||written+part.length>expected)throw new IOException();
       dest.write(part);written+=part.length;
       runOnUiThread(()->{output=dest;reply("next");});
      }
     }catch(Exception e){try{dest.close();}catch(Exception ignored){}runOnUiThread(this::error);}
    });
   }return;
  }
  if(pending!=0)return;
  try{
   if(msg.equals("open")||msg.equals("images")||msg.equals("image")){
    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
    pick.setType(msg.equals("open")?"*/*":"image/*");
    String[] formats={"image/png","image/webp","image/jpeg","application/pdf"};
    pick.putExtra(Intent.EXTRA_MIME_TYPES,msg.equals("open")?formats:Arrays.copyOf(formats,3));
    pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!msg.equals("image"));pick.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
    pending=OPEN;startActivityForResult(pick,OPEN);
   }else if(msg.startsWith("save:")){
    JSONObject info=new JSONObject(msg.substring(5));
    expected=info.getInt("size");written=0;
    if(expected<=0||expected>MAX)throw new IOException();
    String name=info.getString("name").replaceAll("[^a-zA-Z0-9 ._()-]","_");
    String type=name.endsWith(".pdf")?"application/pdf":name.endsWith(".txt")?"text/plain":name.endsWith(".zip")?"application/zip":null;
    if(type==null||name.length()>180)throw new IOException();
    Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type);
    save.putExtra(Intent.EXTRA_TITLE,name);save.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
    pending=SAVE;startActivityForResult(save,SAVE);
   }
  }catch(Exception bad){error();}
 }
 private boolean valid(Uri uri){
  return uri!=null&&"content".equals(uri.getScheme())&&uri.getAuthority()!=null&&!uri.getAuthority().isEmpty()&&!uri.getAuthority().contains("@");
 }
 @Override protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code!=pending)return;
  if(result!=RESULT_OK||data==null){pending=0;reply("cancel");return;}
  if(code==SAVE){
   Uri uri=data.getData();if(!valid(uri)){error();return;}
   work.execute(()->{try{
    OutputStream dest=getContentResolver().openOutputStream(uri,"wt");
    if(dest==null)throw new IOException();
    runOnUiThread(()->{output=dest;reply("next");});
   }catch(Exception e){runOnUiThread(this::error);}});
  }else if(code==OPEN){
   ArrayList<Uri> files=new ArrayList<>();
   if(data.getClipData()!=null){
    int n=data.getClipData().getItemCount();if(n>64){error();return;}
    for(int i=0;i<n;i++)files.add(data.getClipData().getItemAt(i).getUri());
   }else files.add(data.getData());
   flow.drainPermits();work.execute(()->read(files));
  }
 }
 private void read(ArrayList<Uri> files){
  try{
   int total=0;byte[] buf=new byte[98304];
   for(Uri uri:files){
    if(!valid(uri))throw new IOException();
    String name="Document";String type=getContentResolver().getType(uri);
    try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
     if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
    }
    if(name.length()>256)name=name.substring(name.length()-256);
    reply("file:"+new JSONObject().put("name",name).put("type",type==null?"":type));
    try(InputStream in=getContentResolver().openInputStream(uri)){
     if(in==null)throw new IOException();
     int len;
     while((len=in.read(buf))!=-1){
      if(len==0)continue;
      total+=len;if(total>MAX||gone)throw new IOException();
      reply("part:"+Base64.encodeToString(buf,0,len,Base64.NO_WRAP));
      if(!flow.tryAcquire(60,TimeUnit.SECONDS))throw new IOException();
     }
    }
    reply("complete");
   }
   runOnUiThread(()->{pending=0;reply("opened");});
  }catch(Exception e){runOnUiThread(this::error);}
 }
 @Override protected void onDestroy(){
  gone=true;gemini.destroy();work.shutdownNow();if(port!=null)port.close();
  if(output!=null)try{output.close();}catch(IOException ignored){}
  browser.destroy();super.onDestroy();
 }
}
