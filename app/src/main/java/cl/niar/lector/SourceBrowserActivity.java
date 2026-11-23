package cl.niar.lector;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.net.Uri;
import android.webkit.*;
import android.widget.*;

/** Browse a supported source without giving the site a bridge to app data. */
public class SourceBrowserActivity extends Activity {
 private WebView web;
 private String source;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);source=getIntent().getStringExtra("source");if(!"p".equals(source)&&!"s".equals(source)){finish();return;}
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xfff5f3ed);root.setPadding(16,12,16,12);
  root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft()+16,i.getSystemWindowInsetTop()+12,i.getSystemWindowInsetRight()+16,i.getSystemWindowInsetBottom()+12);return i;});setContentView(root);
  TextView title=new TextView(this);title.setText(NovelSources.label(source));title.setTextSize(23);root.addView(title);
  String query=getIntent().getStringExtra("query");if(query==null)query="";
  TextView help=new TextView(this);help.setText(NovelSources.freeSource(source)?"Busca y abre la ficha de una novela.":"Busca en la página de la fuente y abre una novela. Si pide verificación, complétala aquí. También puedes pegar su enlace en Explorar.");root.addView(help);
  Button back=new Button(this);back.setText("← Volver");back.setOnClickListener(v->{if(web.canGoBack())web.goBack();else finish();});root.addView(back);
  Button add=new Button(this);add.setText(getIntent().getBooleanExtra("choose_source",false)?"Usar la edición abierta":"Ver ficha del libro abierto");root.addView(add);
  web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
  web.setWebChromeClient(new WebChromeClient());web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){Uri u=r.getUrl();if("p".equals(source)&&"http".equals(u.getScheme())&&NovelSources.piaotiaHost(u.getHost())){if(r.isForMainFrame())w.loadUrl(u.buildUpon().scheme("https").build().toString());return true;}return !"https".equals(u.getScheme())||!(NovelSources.host(source).equals(u.getHost())||NovelSources.host(source).replace("www.","").equals(u.getHost()));}});
  root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
  add.setOnClickListener(v->{try{String id=Store.bookId(web.getUrl());String url=NovelSources.bookUrl(id);if(getIntent().getBooleanExtra("choose_source",false)){setResult(RESULT_OK,new Intent().putExtra("url",url));finish();}else startActivityForResult(new Intent(this,BookDetailsActivity.class).putExtra("url",url),1);}catch(Exception e){new AlertDialog.Builder(this).setMessage("Abre primero la ficha de una novela en la fuente.").setPositiveButton("Entendido",null).show();}});
  web.loadUrl(NovelSources.freeSource(source)?FreeSources.searchUrl(query,1):"https://www.69shuba.com/");
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==1&&result==RESULT_OK&&data!=null){setResult(RESULT_OK,data);finish();}}
 @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
 @Override protected void onDestroy(){if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}
