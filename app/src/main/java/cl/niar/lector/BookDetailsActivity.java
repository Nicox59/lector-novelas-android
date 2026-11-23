package cl.niar.lector;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import org.jsoup.nodes.Document;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows source information without adding the book or changing the library. */
public class BookDetailsActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private String url,number,sourceId;
 private LinearLayout content;
 private TextView heading,original,author,status,count,updated,latest,description,sourceDescription;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);url=getIntent().getStringExtra("url");
  try{sourceId=Store.bookId(url);number=sourceId.startsWith("x")?sourceId.substring(1):"";url=NovelSources.bookUrl(sourceId);}catch(Exception e){finish();return;}
  getWindow().setStatusBarColor(0xfff5f3ed);getWindow().setNavigationBarColor(0xfff5f3ed);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f3ed);scroll.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
  content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);int pad=dp(22);content.setPadding(pad,dp(10),pad,dp(24));scroll.addView(content);setContentView(scroll);
  button("← Volver a resultados",this::finish);heading=label(getIntent().getStringExtra("title"),25,0xff203b37);heading.setTypeface(android.graphics.Typeface.SERIF,android.graphics.Typeface.BOLD);
  original=label("",14,0xff71807a);field("Fuente",NovelSources.label(sourceId));author=field("Autor", "Cargando…");status=field("Estado", "Cargando…");count=field("Capítulos disponibles", "Contando catálogo…");updated=field("Última actualización", "Cargando…");latest=field("Último capítulo", "Cargando…");
  label("Descripción",19,0xff203b37);description=label("Cargando…",16,0xff203b37);sourceDescription=label("",14,0xff71807a);sourceDescription.setVisibility(View.GONE);
  button("Ver descripción original",()->{boolean show=sourceDescription.getVisibility()!=View.VISIBLE;sourceDescription.setVisibility(show?View.VISIBLE:View.GONE);});
  button(getIntent().getBooleanExtra("choose_source",false)?"Elegir esta edición":"Añadir a mi biblioteca",()->{Intent result=new Intent().putExtra("url",url);setResult(RESULT_OK,result);finish();});
  load();
 }
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 private TextView label(String value,int size,int color){TextView v=new TextView(this);v.setText(value==null?"":value);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(6),0,dp(6));content.addView(v);return v;}
 private TextView field(String label,String value){label(label,14,0xff71807a);return label(value,16,0xff203b37);}
 private void button(String name,Runnable action){Button b=new Button(this);b.setText(name);b.setOnClickListener(v->action.run());content.addView(b);}
 private void post(Runnable action){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())action.run();});}
 private static String present(String s){return s==null||s.isBlank()?"No indicado por la fuente":s;}
 private void load(){io.execute(()->{
  try(Store store=new Store(this)){
   NovelSources.Catalog catalog=number.isEmpty()?store.loadCatalog(sourceId):null;
   BookDetails details=catalog==null?BookDetails.parse(store.fetch(url)):catalog.details();
   if(details.title.isBlank())throw new IllegalStateException("La fuente no mostró la ficha; podría requerir verificación.");
   post(()->{if(heading.getText().toString().isBlank())heading.setText(details.title);original.setText(details.title);author.setText(present(details.author));status.setText(BookDetails.statusLabel(details.status,details.latest));updated.setText(present(details.updated));latest.setText(present(details.latest));sourceDescription.setText(present(details.description));description.setText(details.description.isBlank()?"No indicada por la fuente":"Traduciendo descripción al inglés…");});
   String chapterCount;
   if(catalog==null)chapterCount=BookDetails.countChapters(store,number,50);
   else{int locked=0;for(var chapter:catalog.chapters())if(chapter.locked())locked++;chapterCount=catalog.chapters().size()+" capítulos"+(locked>0?" · "+locked+" bloqueados en la fuente":"");}
   post(()->count.setText(chapterCount));
   if(!details.description.isBlank()||!details.latest.isBlank())try(English english=new English()){
    if(!details.latest.isBlank()){String title=english.text(details.latest);post(()->latest.setText(title+"\n"+details.latest));}
    if(!details.description.isBlank()){String translated=english.text(details.description);post(()->description.setText(translated));}
   }catch(Exception failure){if(!details.description.isBlank())post(()->description.setText(details.description+"\n\nNo se pudo traducir la descripción; se muestra el original."));}
  }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
  catch(Exception failure){post(()->{String fallback="No disponible · revisa la conexión o la verificación de la fuente";author.setText(fallback);status.setText(fallback);count.setText(fallback);updated.setText(fallback);latest.setText(fallback);description.setText(fallback);});}
 });}
 @Override protected void onDestroy(){io.shutdownNow();super.onDestroy();}
}
