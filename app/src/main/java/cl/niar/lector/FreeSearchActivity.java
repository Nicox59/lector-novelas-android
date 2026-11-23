package cl.niar.lector;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import org.jsoup.nodes.Document;
import java.util.concurrent.*;

/** Native translated results; search and downloads use the same canonical source URLs. */
public class FreeSearchActivity extends Activity {
 private String source,query;private LinearLayout root,results;private TextView status;private int generation;
 private final ExecutorService io=Executors.newSingleThreadExecutor(),translations=Executors.newSingleThreadExecutor();
 @Override public void onCreate(Bundle state){
  super.onCreate(state);source=getIntent().getStringExtra("source");query=getIntent().getStringExtra("query");if(!"p".equals(source)||query==null||query.isBlank()){finish();return;}
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff5f3ed);scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,20,24,24);scroll.addView(root);setContentView(scroll);
  button(root,"← Explorar",this::finish);label(root,NovelSources.label(source),23);label(root,"Búsqueda: "+query,16);
  button(root,"Ver página de la fuente",()->startActivityForResult(new Intent(this,SourceBrowserActivity.class).putExtra("source",source).putExtra("query",query).putExtra("choose_source",getIntent().getBooleanExtra("choose_source",false)),2));
  status=label(root,"Buscando…",15);results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);root.addView(results);load(1);
 }
 private void load(int page){int token=++generation;status.setText("Buscando…");results.removeAllViews();io.execute(()->{
  try(Store store=new Store(this)){
   String url=FreeSources.searchUrl(query,page);FreeSources.SearchPage data=FreeSources.search(store.fetch(url),source,page);
   post(token,()->{
    status.setText(data.books().isEmpty()?"No se encontraron novelas. Prueba el título original en chino.":"Página "+page+" de "+data.pages()+" · "+data.books().size()+" resultados");
    for(var book:data.books()){
     LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(22,22,22,22);card.setBackgroundColor(android.graphics.Color.WHITE);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=18;results.addView(card,lp);
     TextView title=label(card,book.title(),21);label(card,book.title()+"\nAutor: "+book.author()+"\nFuente: "+NovelSources.label(book.id()),14);TextView description=label(card,"Cargando descripción…",15);
     button(card,"Ver ficha →",()->startActivityForResult(new Intent(this,BookDetailsActivity.class).putExtra("url",NovelSources.bookUrl(book.id())).putExtra("title",title.getText().toString()).putExtra("choose_source",getIntent().getBooleanExtra("choose_source",false)),1));
     translations.execute(()->{try(Store detailsStore=new Store(this);English english=new English()){
      String translated=english.text(book.title());post(token,()->title.setText(translated));BookDetails info=FreeSources.details(detailsStore.fetch(NovelSources.bookUrl(book.id())));String desc=info.description.isBlank()?"Sin descripción en la fuente":english.text(info.description);post(token,()->description.setText(desc));
     }catch(Exception error){post(token,()->description.setText("Consulta la ficha para ver los datos de la fuente."));}});
    }
    if(page>1)button(results,"← Página anterior",()->load(page-1));if(page<data.pages())button(results,"Página siguiente →",()->load(page+1));
   });
  }catch(Exception e){post(token,()->status.setText("No se pudo buscar: "+e.getMessage()));}
 });}
 private void post(int token,Runnable action){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&token==generation)action.run();});}
 private TextView label(LinearLayout parent,String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(0xff203b37);v.setPadding(0,8,0,8);parent.addView(v);return v;}
 private void button(LinearLayout parent,String text,Runnable action){Button b=new Button(this);b.setText(text);b.setOnClickListener(v->action.run());parent.addView(b);}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if((req==1||req==2)&&result==RESULT_OK&&data!=null){setResult(RESULT_OK,data);finish();}}
 @Override protected void onDestroy(){generation++;io.shutdownNow();translations.shutdownNow();super.onDestroy();}
}
