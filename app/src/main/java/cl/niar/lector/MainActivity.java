package cl.niar.lector;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.webkit.*;
import android.net.Uri;
import androidx.work.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 Store store; FrameLayout shell,drawerOverlay; TextView menuButton; LinearLayout root,content; ScrollView scroll; TextView batchStatus; String book="",chapter="",screen="",selectedGroup="Todos",filter=""; boolean english=true;int ink=0xff203b37,muted=0xff71807a,paper=0xfff5f3ed,accent=0xff316c5c;
 String samsungChapter="";ArrayList<String> samsungParts=new ArrayList<>(),samsungResults=new ArrayList<>();
 private final ExecutorService searchCatalogIo=Executors.newFixedThreadPool(2);
 private final ExecutorService searchTranslationIo=Executors.newSingleThreadExecutor();
 private SearchRender activeSearch;
 private WebView sourceWeb;
 ExecutorService io=Executors.newSingleThreadExecutor(),titleIo=Executors.newSingleThreadExecutor();
 Set<String> translatingTitles=Collections.synchronizedSet(new HashSet<>()),translatingBooks=Collections.synchronizedSet(new HashSet<>());
 Map<String,TextView> titleRows=new HashMap<>(),bookTitleViews=new HashMap<>(),bookOriginalViews=new HashMap<>();Map<String,TextView> dashboardStatuses=new HashMap<>(); Map<String,ProgressBar> dashboardBars=new HashMap<>(); TextView dashboardTotals; Handler handler=new Handler(Looper.getMainLooper());
 Runnable ticker=new Runnable(){public void run(){if("book".equals(screen)&&batchStatus!=null)batchStatus.setText(batchDescription(book));if("dashboard".equals(screen)||"downloads".equals(screen))refreshDashboard();handler.postDelayed(this,2000);}};
 public void onCreate(Bundle b){super.onCreate(b);store=new Store(this);getWindow().setStatusBarColor(paper);getWindow().setNavigationBarColor(paper);getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);WorkManager.getInstance(this).enqueueUniquePeriodicWork("catalog-sync",ExistingPeriodicWorkPolicy.KEEP,new PeriodicWorkRequest.Builder(SyncWorker.class,24,TimeUnit.HOURS).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build());dashboard();handler.post(ticker);}
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 void base(String heading,String sub){sourceWeb=null;cancelSearchRender();batchStatus=null;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(paper);root.setPadding(dp(24),dp(20),dp(24),dp(12));shell=new FrameLayout(this);shell.setOnApplyWindowInsetsListener((view,insets)->{view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});drawerOverlay=null;shell.addView(root,new FrameLayout.LayoutParams(-1,-1));setContentView(shell);TextView h=text(heading,28,ink);h.setPadding(dp(54),0,0,0);h.setTypeface(Typeface.SERIF,Typeface.BOLD);root.addView(h);TextView st=text(sub==null?"":sub,13,muted);st.setPadding(0,dp(6),0,dp(18));root.addView(st);scroll=new ScrollView(this);scroll.setFillViewport(true);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));menuButton=text("☰",26,accent);menuButton.setGravity(Gravity.CENTER);menuButton.setContentDescription("Abrir menú");menuButton.setBackground(shape(0xffe5ece5,14));FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.LEFT);mp.leftMargin=dp(20);mp.topMargin=dp(14);shell.addView(menuButton,mp);menuButton.setOnClickListener(v->showMenu());}
 TextView button(String name,Runnable r){TextView b=text(name,14,accent);b.setGravity(Gravity.CENTER);b.setPadding(dp(15),dp(12),dp(15),dp(12));b.setMinHeight(dp(48));b.setTypeface(null,Typeface.BOLD);b.setBackground(shape(0xffe5ece5,14));b.setOnClickListener(v->r.run());return b;}
 void addButton(String name,Runnable r){TextView b=button(name,r);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);content.addView(b,lp);}
 void actions(String a,Runnable ar,String b,Runnable br){LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(0,0,dp(5),dp(10));row.addView(button(a,ar),lp);row.addView(button(b,br),new LinearLayout.LayoutParams(0,-2,1));content.addView(row);}
 LinearLayout card(){return card(content);}
 private LinearLayout card(LinearLayout parent){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(shape(Color.WHITE,18));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(14);parent.addView(c,lp);return c;}
 void section(String name){TextView t=text(name,17,ink);t.setTypeface(null,Typeface.BOLD);t.setPadding(0,dp(14),0,dp(12));content.addView(t);}
 void showMenu(){
  if(drawerOverlay!=null&&drawerOverlay.getVisibility()==View.VISIBLE)return;
  drawerOverlay=new FrameLayout(this);View scrim=new View(this);scrim.setBackgroundColor(0x66000000);scrim.setOnClickListener(v->closeMenu());drawerOverlay.addView(scrim,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(22),dp(24),dp(22),dp(22));panel.setBackgroundColor(paper);panel.setElevation(dp(16));int width=Math.min(dp(320),getResources().getDisplayMetrics().widthPixels-dp(48));FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(width,-1,Gravity.LEFT);drawerOverlay.addView(panel,pp);
  TextView brand=text("Tu espacio\nde lectura",27,ink);brand.setTypeface(Typeface.SERIF,Typeface.BOLD);panel.addView(brand);TextView description=text("Biblioteca personal",13,muted);description.setPadding(0,dp(8),0,dp(28));panel.addView(description);
  String active="dashboard".equals(screen)?"Inicio":"downloads".equals(screen)?"Descargas":("library".equals(screen)||"book".equals(screen)||"reader".equals(screen)||"archived".equals(screen))?"Libros":"history".equals(screen)?"Historial":"Explorar";
  for(String option:new String[]{"Inicio","Libros","Descargas","Historial","Explorar","Traducción"}){TextView item=text(option,18,active.equals(option)?Color.WHITE:ink);item.setTypeface(null,active.equals(option)?Typeface.BOLD:Typeface.NORMAL);item.setPadding(dp(18),dp(16),dp(18),dp(16));item.setMinHeight(dp(52));if(active.equals(option))item.setBackground(shape(accent,14));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);panel.addView(item,lp);item.setOnClickListener(v->{saveProgress();closeMenu();if(option.equals("Inicio"))dashboard();else if(option.equals("Libros"))library();else if(option.equals("Descargas"))downloads();else if(option.equals("Historial"))history();else if(option.equals("Traducción"))startActivity(new Intent(this,TranslationSettingsActivity.class));else explore();});}
  panel.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));TextView close=button("Cerrar menú ×",this::closeMenu);panel.addView(close);shell.addView(drawerOverlay,new FrameLayout.LayoutParams(-1,-1));root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);menuButton.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);panel.setTranslationX(-width);panel.animate().translationX(0).setDuration(180).start();brand.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
 }
 void closeMenu(){if(drawerOverlay!=null){shell.removeView(drawerOverlay);drawerOverlay=null;}root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);menuButton.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
 void message(String s){new AlertDialog.Builder(this).setMessage(s).setPositiveButton("Entendido",null).show();}
 void busy(String label,Callable<String> work,Runnable after){ProgressDialog p=new ProgressDialog(this);p.setMessage(label);p.setCancelable(false);p.show();io.execute(()->{try{String result=work.call();runOnUiThread(()->{if(!isFinishing()){p.dismiss();if(after!=null)after.run();if(result!=null&&!result.isBlank())Toast.makeText(this,result,Toast.LENGTH_LONG).show();}});}catch(Exception e){runOnUiThread(()->{if(!isFinishing()){p.dismiss();message("No se pudo completar: "+e.getMessage());}});}});}
 void dashboard(){
  screen="dashboard";dashboardStatuses.clear();dashboardBars.clear();base("Tu espacio de lectura","Avance y descargas, de un vistazo");
  LinearLayout summary=card();TextView kicker=text("TU BIBLIOTECA EN NÚMEROS",12,accent);kicker.setTypeface(null,Typeface.BOLD);summary.addView(kicker);dashboardTotals=text("",19,ink);dashboardTotals.setPadding(0,dp(12),0,0);summary.addView(dashboardTotals);
  section("Continuar leyendo");
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT h.book,h.url,COALESCE(b.title_en,b.title),b.title,COALESCE(c.title_en,c.title),h.fraction FROM history h JOIN books b ON b.id=h.book JOIN chapters c ON c.url=h.url WHERE b.archived=0 AND h.visited=(SELECT MAX(h2.visited) FROM history h2 WHERE h2.book=h.book) ORDER BY h.visited DESC LIMIT 3",null)){
   if(c.getCount()==0)content.addView(text("Elige un libro para empezar tu recorrido.",15,muted));
   while(c.moveToNext()){String id=c.getString(0),url=c.getString(1);LinearLayout item=card();TextView title=text(c.getString(2),20,ink);title.setTypeface(Typeface.SERIF,Typeface.BOLD);item.addView(title);TextView original=text(c.getString(3),12,muted);original.setPadding(0,dp(5),0,dp(10));item.addView(original);item.addView(text(c.getString(4)+" · "+Math.round(c.getDouble(5)*100)+"% del capítulo",14,muted));TextView resume=button("Continuar →",()->{book=id;open(url);});item.addView(resume);}
  }
  refreshDashboard();
 }
 void downloads(){
  screen="downloads";dashboardTotals=null;dashboardStatuses.clear();dashboardBars.clear();base("Descargas","Prepara capítulos para leer sin conexión");
  section("Lectura offline");content.addView(text("Elige cuántos capítulos descargar y traducir al inglés. Puedes pausar y retomar.",14,muted));
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT id,COALESCE(title_en,title),title FROM books WHERE archived=0 ORDER BY rowid DESC",null)){
   if(c.getCount()==0)addButton("Explorar libros",this::explore);
   while(c.moveToNext()){String id=c.getString(0);LinearLayout item=card();TextView title=text(c.getString(1),18,ink);title.setTypeface(null,Typeface.BOLD);item.addView(title);item.addView(text(c.getString(2),12,muted));TextView status=text("",14,muted);status.setPadding(0,dp(10),0,dp(8));item.addView(status);dashboardStatuses.put(id,status);ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(ColorStateList.valueOf(accent));item.addView(progress,new LinearLayout.LayoutParams(-1,dp(16)));dashboardBars.put(id,progress);LinearLayout controls=new LinearLayout(this);item.addView(button("Descargar más capítulos",()->chooseOfflineRange(id,false)));TextView resume=button("Retomar",()->controlOffline(id,false));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(6);controls.addView(resume,lp);controls.addView(button("Pausar",()->controlOffline(id,true)),new LinearLayout.LayoutParams(0,-2,1));item.addView(controls);TextView improve=button("Mejorar traducciones",()->improveOffline(id));item.addView(improve);}
  }
  refreshDashboard();
 }
 void controlOffline(String id,boolean pause){if(pause){WorkManager.getInstance(this).cancelUniqueWork(OfflineWorker.name(id));ContentValues v=new ContentValues();v.put("status","Pausado");v.put("token",UUID.randomUUID().toString());store.getWritableDatabase().update("batches",v,"book=?",new String[]{id});}else{if(!store.hasBatch(id)){chooseOfflineRange(id,false);return;}try{OfflineWorker.resume(this,store,id);}catch(Exception e){message(e.getMessage());}}if("downloads".equals(screen))refreshDashboard();}
 void refreshDashboard(){
  if(dashboardTotals!=null){try(Cursor c=store.getReadableDatabase().rawQuery("SELECT (SELECT count(*) FROM books WHERE archived=0),(SELECT count(*) FROM chapters c JOIN books b ON b.id=c.book WHERE b.archived=0 AND c.translated IS NOT NULL),(SELECT count(*) FROM history h JOIN books b ON b.id=h.book WHERE b.archived=0)",null)){c.moveToFirst();dashboardTotals.setText("Libros: "+c.getInt(0)+"   ·   Inglés offline: "+c.getInt(1)+" capítulos   ·   Visitados: "+c.getInt(2));}}
  for(Map.Entry<String,TextView> entry:dashboardStatuses.entrySet()){String id=entry.getKey();entry.getValue().setText(batchDescription(id));int[] counts=store.batchProgress(id);ProgressBar p=dashboardBars.get(id);if(p!=null){p.setMax(Math.max(1,counts[0]));p.setProgress(counts[1]);}}
 }
 void library(){screen="library";bookTitleViews.clear();bookOriginalViews.clear();base("Tu biblioteca","Un lugar para perderte entre historias");TextView manage=text("+ Crear grupo",14,accent);manage.setPadding(0,dp(4),0,dp(8));manage.setGravity(Gravity.END);manage.setOnClickListener(v->createGroup());content.addView(manage);HorizontalScrollView chips=new HorizontalScrollView(this);chips.setHorizontalScrollBarEnabled(false);LinearLayout groups=new LinearLayout(this);ArrayList<String> names=new ArrayList<>();names.add("Todos");try(Cursor c=store.getReadableDatabase().rawQuery("SELECT name FROM collections ORDER BY name",null)){while(c.moveToNext())names.add(c.getString(0));}for(String name:names){TextView t=button(name,()->{selectedGroup=name;library();});if(name.equals(selectedGroup)){t.setBackground(shape(accent,14));t.setTextColor(Color.WHITE);}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(0,dp(12),dp(8),dp(4));groups.addView(t,lp);}chips.addView(groups);content.addView(chips);addButton("Libros retirados",this::archivedBooks);section("Tus lecturas");
 String query="SELECT b.id,b.title,b.title_en,(SELECT count(*) FROM chapters WHERE book=b.id),(SELECT count(*) FROM chapters WHERE book=b.id AND translated IS NOT NULL),(SELECT ord FROM chapters WHERE url=b.last),b.last FROM books b WHERE b.archived=0"+(selectedGroup.equals("Todos")?"":" AND EXISTS(SELECT 1 FROM book_groups g WHERE g.book=b.id AND g.name=?)")+" ORDER BY b.rowid DESC";
 try(Cursor c=store.getReadableDatabase().rawQuery(query,selectedGroup.equals("Todos")?null:new String[]{selectedGroup})){if(c.getCount()==0)content.addView(text("Aquí aparecerán los libros de tu colección.",16,muted));while(c.moveToNext()){String id=c.getString(0),original=c.getString(1),en=c.getString(2),last=c.getString(6);int total=c.getInt(3),offline=c.getInt(4),position=c.isNull(5)?0:c.getInt(5)+1;LinearLayout outer=card();outer.setOrientation(LinearLayout.HORIZONTAL);TextView cover=text("N\nNOVEL",20,Color.WHITE);cover.setTypeface(Typeface.SERIF,Typeface.BOLD);cover.setGravity(Gravity.CENTER);cover.setBackground(shape(accent,10));cover.setContentDescription("Portada tipográfica");LinearLayout.LayoutParams coverLp=new LinearLayout.LayoutParams(dp(85),dp(130));coverLp.rightMargin=dp(18);outer.addView(cover,coverLp);LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);outer.addView(item,new LinearLayout.LayoutParams(0,-2,1));TextView label=text(en==null?original:en,20,ink);label.setTypeface(Typeface.SERIF,Typeface.BOLD);item.addView(label);TextView sub=text(en==null?"":original,12,muted);sub.setPadding(0,dp(6),0,dp(12));item.addView(sub);item.addView(text("Fuente: "+store.sourceLabel(id),12,muted));item.addView(text((position>0?"En capítulo "+position+" de "+total:"Por empezar · "+total+" capítulos")+"  ·  "+offline+" en inglés offline",13,muted));ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(Math.max(total,1));progress.setProgress(position);progress.setProgressTintList(ColorStateList.valueOf(accent));item.addView(progress,new LinearLayout.LayoutParams(-1,dp(16)));TextView open=button(position>0?"Continuar →":"Leer →",()->{book=id;if(last!=null&&!last.isBlank())open(last);else book();});LinearLayout links=new LinearLayout(this);links.addView(open,new LinearLayout.LayoutParams(0,-2,1));TextView group=button("•••",()->bookOptions(id,en==null?original:en));group.setContentDescription("Opciones del libro");LinearLayout.LayoutParams glp=new LinearLayout.LayoutParams(dp(52),-2);glp.leftMargin=dp(8);links.addView(group,glp);item.addView(links);outer.setOnClickListener(v->{book=id;book();});bookTitleViews.put(id,label);bookOriginalViews.put(id,sub);if(en==null)translateBookTitle(id,original);}}}
 void bookOptions(String id,String title){
  new AlertDialog.Builder(this).setTitle(title)
   .setItems(new String[]{"Grupos del libro","Cambiar fuente…","Eliminar libro…"},(dialog,which)->{
    if(which==0)chooseGroups(id);else if(which==1)changeSource(id);else chooseBookRemoval(id,title);
   }).setNegativeButton("Cancelar",null).show();
 }
 void chooseBookRemoval(String id,String title){
  new AlertDialog.Builder(this).setTitle("¿Qué quieres hacer con «"+title+"»?")
   .setItems(new String[]{"Quitar y conservar descargas","Eliminar libro y descargas…"},(dialog,which)->{
    if(which==0)removeBook(id,false,this::library);
    else confirmBookDeletion(id,title,this::library);
   }).setNegativeButton("Cancelar",null).show();
 }
 void confirmBookDeletion(String id,String title,Runnable after){
  new AlertDialog.Builder(this).setTitle("¿Eliminar «"+title+"»?")
   .setMessage("Se borrarán los capítulos descargados, las traducciones guardadas y el avance de lectura de este libro.")
   .setNegativeButton("Cancelar",null)
   .setPositiveButton("Eliminar todo",(dialog,which)->removeBook(id,true,after)).show();
 }
 void removeBook(String id,boolean deleteDownloads,Runnable after){
  busy(deleteDownloads?"Eliminando libro y descargas…":"Quitando de la biblioteca…",()->{
   store.removeBook(id,deleteDownloads);
   return deleteDownloads?"Libro y descargas eliminados":"Libro movido a Libros retirados";
  },()->{
   WorkManager.getInstance(this).cancelUniqueWork(OfflineWorker.name(id));
   after.run();
  });
 }
 void archivedBooks(){
  screen="archived";
  base("Libros retirados","Restaura los libros con sus descargas o elimínalos del dispositivo.");
  addButton("← Biblioteca",this::library);
  try(Cursor cursor=store.getReadableDatabase().rawQuery(
    "SELECT id,COALESCE(title_en,title) FROM books WHERE archived=1 ORDER BY rowid DESC",null)){
   if(cursor.getCount()==0)content.addView(text("No hay libros retirados.",16,muted));
   while(cursor.moveToNext()){
    String id=cursor.getString(0),title=cursor.getString(1);
    LinearLayout item=card();
    item.addView(text(title,19,ink));
    item.addView(button("Restaurar a la biblioteca",()->{
     store.restoreBook(id);
     selectedGroup="Todos";
     library();
    }));
    item.addView(button("Eliminar libro y descargas…",()->confirmBookDeletion(id,title,this::archivedBooks)));
   }
  }
 }
 void createGroup(){EditText e=new EditText(this);e.setHint("Por ejemplo: Cultivo, Marvel, Pendientes");new AlertDialog.Builder(this).setTitle("Nuevo grupo").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Crear",(d,w)->{String name=e.getText().toString().trim();if(name.isEmpty())return;if(name.equals("Todos")){message("Elige otro nombre para el grupo");return;}ContentValues v=new ContentValues();v.put("name",name);store.getWritableDatabase().insertWithOnConflict("collections",null,v,android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE);library();}).show();}
 void chooseGroups(String id){ArrayList<String> names=new ArrayList<>();Set<String> chosen=new HashSet<>();try(Cursor c=store.getReadableDatabase().rawQuery("SELECT name FROM collections ORDER BY name",null)){while(c.moveToNext())names.add(c.getString(0));}if(names.isEmpty()){createGroup();return;}try(Cursor c=store.getReadableDatabase().rawQuery("SELECT name FROM book_groups WHERE book=?",new String[]{id})){while(c.moveToNext())chosen.add(c.getString(0));}boolean[] checked=new boolean[names.size()];for(int i=0;i<checked.length;i++)checked[i]=chosen.contains(names.get(i));new AlertDialog.Builder(this).setTitle("Grupos del libro").setMultiChoiceItems(names.toArray(new String[0]),checked,(d,which,on)->checked[which]=on).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(d,w)->{android.database.sqlite.SQLiteDatabase db=store.getWritableDatabase();db.beginTransaction();try{db.delete("book_groups","book=?",new String[]{id});for(int i=0;i<names.size();i++)if(checked[i]){ContentValues v=new ContentValues();v.put("book",id);v.put("name",names.get(i));db.insert("book_groups",null,v);}db.setTransactionSuccessful();}finally{db.endTransaction();}if(screen.equals("library"))library();else book();}).show();}
 void addLink(){EditText e=new EditText(this);e.setHint("Enlace de xszj.org, piaotia.com o 69shuba");e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);new AlertDialog.Builder(this).setTitle("Añadir por enlace").setView(e).setNegativeButton("Cancelar",null).setPositiveButton("Añadir",(d,w)->importBook(e.getText().toString(),null)).show();}
 void importBook(String url,Runnable onAdded){
  try{
   String id=Store.bookId(url);
   busy("Añadiendo libro…",()->{
    if(store.restoreBook(id))return "Libro restaurado";
    store.sync(id);
    return "Libro añadido";
   },onAdded);
  }catch(IllegalArgumentException error){message(error.getMessage());}
 }
 String batchDescription(String id){int[] counts=store.batchProgress(id);String status="Listo para preparar",error="",target="";try(Cursor c=store.getReadableDatabase().rawQuery("SELECT status,error,target FROM batches WHERE book=?",new String[]{id})){if(c.moveToFirst()){status=c.getString(0);error=c.getString(1);target=c.getString(2);}}String issues=store.batchIssues(id);int start=store.batchStart(id);return (target==null||target.isEmpty()?"INGLÉS GUARDADO":NovelTranslator.label(target))+"  ·  "+counts[1]+" / "+counts[0]+(counts[0]>0?" \u00b7 cap\u00edtulos "+(start+1)+"\u2013"+(start+counts[0]):"")+"\n"+status+(error==null||error.isBlank()?"":"\n"+error)+(issues.isEmpty()?"":"\nPendientes de mejora: "+issues.split("\n").length+". Revisa el detalle.\n"+issues);}
 void improveOffline(String id){chooseOfflineRange(id,true);}
 void chooseOfflineRange(String id,boolean improve){
  int total=store.chapterCount(id);if(total==0){message("Actualiza el catálogo antes de preparar capítulos.");return;}
  int next=improve?0:store.nextDownloadIndex(id);
  if(!improve&&next>=total){message("No hay capítulos posteriores para descargar. Actualiza el catálogo para buscar capítulos nuevos.");return;}
  int position=1;
  if(improve){try(Cursor c=store.getReadableDatabase().rawQuery("SELECT count(*) FROM chapters c WHERE c.book=? AND c.ord<=(SELECT ord FROM chapters WHERE url=(SELECT last FROM books WHERE id=?))",new String[]{id,id})){if(c.moveToFirst()&&c.getInt(0)>0)position=c.getInt(0);}}
  else position=next+1;
  LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(24),dp(8),dp(24),0);
  EditText start=new EditText(this);start.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);start.setContentDescription("Capítulo inicial");start.setText(String.valueOf(position));
  if(improve){fields.addView(text("Capítulo inicial",14,ink));fields.addView(start);}
  EditText count=new EditText(this);count.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);count.setContentDescription("Cantidad de capítulos");count.setText(String.valueOf(Math.min(total-position+1,store.hasBatch(id)?store.batchCount(id):100)));
  fields.addView(text("Cantidad de capítulos",14,ink));fields.addView(count);
  TextView error=text("",14,0xffa52727);fields.addView(error);
  int missing=improve?0:store.missingBeforeDownloadIndex(id,next);
  String description=improve?total+" capítulos disponibles. Elige desde dónde empezar y cuántos preparar. Los capítulos terminados se conservan.":"Comenzará en el capítulo "+(next+1)+". Hay "+(total-next)+" capítulos posteriores disponibles."+(missing>0?" Hay "+missing+" capítulos anteriores sin traducción guardada; no se incluyen en esta descarga.":"")+(store.hasBatch(id)?" Al iniciar se reemplaza la cola actual de este libro; los capítulos guardados se conservan.":"");
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(improve?"Mejorar traducciones":"Descargar más capítulos").setMessage(description).setView(fields).setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   try{int first=improve?Integer.parseInt(start.getText().toString().trim()):next+1,quantity=Integer.parseInt(count.getText().toString().trim());OfflineWorker.startRange(this,store,id,improve,first-1,quantity);dialog.dismiss();if("downloads".equals(screen))refreshDashboard();else downloads();}
   catch(NumberFormatException e){error.setText(improve?"Indica números enteros en ambos campos.":"Indica una cantidad entera de capítulos.");}
   catch(Exception e){error.setText(e.getMessage());}
  }));dialog.show();
 }
 void pauseOffline(){WorkManager.getInstance(this).cancelUniqueWork(OfflineWorker.name(book));ContentValues v=new ContentValues();v.put("status","Pausado");v.put("token",UUID.randomUUID().toString());store.getWritableDatabase().update("batches",v,"book=?",new String[]{book});book();}
 void book(){screen="book";titleRows.clear();String original=book,title=book,last="";try(Cursor c=store.getReadableDatabase().rawQuery("SELECT title,title_en,last FROM books WHERE id=?",new String[]{book})){if(c.moveToFirst()){original=c.getString(0);title=c.isNull(1)?original:c.getString(1);last=c.getString(2);}}base(title,original);if(title.equals(original))translateBookTitle(book,original);String saved=last;actions("← Biblioteca",this::library,"Grupos",()->chooseGroups(book));if(!saved.isBlank())addButton("Continuar lectura →",()->open(saved));addButton("Ver descargas y avance",this::downloads);actions("Actualizar catálogo",()->busy("Buscando capítulos…",()->store.refreshCatalog(book)+" nuevos",this::book),"Traducir títulos",()->translateTitles(book,true));actions("Traducción",()->startActivity(new Intent(this,TranslationSettingsActivity.class)),"Glosario del libro",()->editGlossary(book));String id=book,name=title;content.addView(text("Fuente: "+store.sourceLabel(id),14,muted));addButton("Cambiar fuente…",()->changeSource(id));addButton("Eliminar libro…",()->chooseBookRemoval(id,name));section("Capítulos");
 try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,COALESCE(title_en,title),translated IS NOT NULL,source_locked FROM chapters WHERE book=? ORDER BY ord,rowid",new String[]{book})){while(c.moveToNext()){String url=c.getString(0);TextView row=text(c.getString(1)+(c.getInt(2)==1?"   ·  EN offline":"")+(c.getInt(3)==1?"   ·  Bloqueado en la fuente":""),16,ink);row.setPadding(dp(4),dp(16),dp(4),dp(16));content.addView(row);titleRows.put(url,row);View line=new View(this);line.setBackgroundColor(0xffe2e5dc);content.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));row.setOnClickListener(v->open(url));}}translateTitles(book,false);}
 void open(String url){
  saveProgress();
  String original=null;
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT original FROM chapters WHERE url=?",new String[]{url})){
   if(c.moveToFirst())original=c.getString(0);
  }
  Runnable show=()->{chapter=url;reader(true);};
  if(original==null)busy("Descargando capítulo…",()->{store.download(url);return "";},show);
  else show.run();
 }
 void reader(boolean restore){
  screen="reader";String title="",source="",tr=null;int offset=0;
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT title,original,translated,title_en FROM chapters WHERE url=?",new String[]{chapter})){if(c.moveToFirst()){title=english?TranslationTitles.display(c.getString(0),c.getString(3)):c.getString(0);source=c.getString(1);tr=c.getString(2);}}
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT scroll FROM history WHERE url=?",new String[]{chapter})){if(c.moveToFirst()&&restore)offset=c.getInt(0);}
  base(title,store.sourceLabel(book)+" · "+(tr==null?"sin traducción guardada":store.translationLabel(chapter)));
  actions("← Capítulos",()->{saveProgress();book();},english?"Ver chino":"Ver inglés",()->{saveProgress();english=!english;reader(true);});
  actions("← Capítulo anterior",()->openAdjacentChapter(false),"Siguiente capítulo →",()->openAdjacentChapter(true));
  addButton(tr==null?"Traducir capítulo…":"Traducir de nuevo…",this::chooseTranslationEngine);
  if(tr!=null)addButton("Versiones anteriores",this::translationVersions);
  TextView body=text(english&&tr!=null?tr:source,20,ink);body.setTypeface(Typeface.SERIF);body.setLineSpacing(dp(8),1.15f);body.setTextIsSelectable(true);body.setPadding(0,dp(20),0,dp(35));content.addView(body);
  addButton("Siguiente capítulo →",()->openAdjacentChapter(true));
  int position=offset;ScrollView chapterScroll=scroll;
  chapterScroll.post(()->{if(scroll==chapterScroll){chapterScroll.scrollTo(0,position);saveProgress();}});
 }
 private void openAdjacentChapter(boolean next){
  String direction=next?"ASC":"DESC",comparison=next?">":"<";
  String query="SELECT other.url FROM chapters current JOIN chapters other ON current.book=other.book "
   +"WHERE current.url=? AND (other.ord,other.rowid) "+comparison+" (current.ord,current.rowid) "
   +"ORDER BY other.ord "+direction+",other.rowid "+direction+" LIMIT 1";
  try(Cursor c=store.getReadableDatabase().rawQuery(query,new String[]{chapter})){
   if(c.moveToFirst())open(c.getString(0));
   else message(next?"Último capítulo disponible":"Primer capítulo disponible");
  }
 }
 void chooseTranslationEngine(){
  String[] engines={"",SamsungPackTranslator.ID,"gemini","mlkit","galaxy"};
  String[] labels={"Predeterminado · "+NovelTranslator.label(NovelTranslator.preferred(this)),
   "Samsung local · sin conexión","Gemini · nube","Google local","Galaxy AI / sistema (experimental)","Samsung · abrir Intérprete"};
  new AlertDialog.Builder(this).setTitle("Motor de traducción").setItems(labels,(dialog,which)->{
   if(which==engines.length)translateWithSamsung();else translateChapter(engines[which]);
  }).setNegativeButton("Cancelar",null).show();
 }
 void translateChapter(String engine){
  saveProgress();String selected=chapter,selectedBook=book;
  busy("Traduciendo capítulo · "+NovelTranslator.label(engine.isEmpty()?NovelTranslator.preferred(this):engine)+"…",()->{
   String source,title,previous;try(Cursor c=store.getReadableDatabase().rawQuery("SELECT original,title,translated FROM chapters WHERE url=?",new String[]{selected})){if(!c.moveToFirst())throw new Exception("Capítulo no encontrado");source=c.getString(0);title=c.getString(1);previous=c.getString(2);}
   if(source==null)source=store.download(selected);
   if(source.startsWith(title))source=title+"\n\n"+source.substring(title.length()).stripLeading();
   try(NovelTranslator translator=new NovelTranslator(this,store.bookTitle(selectedBook),store.glossary(selectedBook),engine)){NovelTranslator.Result result=translator.text(source);if(!result.fallbackReason.isEmpty()&&previous!=null)return "Gemini: "+result.fallbackReason+". Se conserva la traducción anterior.";store.saveTranslation(selected,result,null);return (result.fallbackReason.isEmpty()?"Guardado · ":"Gemini: "+result.fallbackReason+" · Guardado con ")+NovelTranslator.label(result.engine);}
  },()->{english=true;reader(true);});
 }
 void translateWithSamsung(){
  String source;try(Cursor c=store.getReadableDatabase().rawQuery("SELECT original FROM chapters WHERE url=?",new String[]{chapter})){if(!c.moveToFirst()||c.isNull(0)){message("Primero abre el capítulo con conexión para descargar su texto.");return;}source=c.getString(0);}
  ArrayList<String> parts=new ArrayList<>(GeminiEnglish.blocks(source,1800));if(parts.isEmpty()){message("El capítulo no tiene texto para traducir.");return;}
  new AlertDialog.Builder(this).setTitle("Traducir con Samsung").setMessage("Samsung abrirá "+parts.size()+" parte(s). En cada una, espera la traducción y pulsa Sustituir para continuar. Antes de guardar podrás revisar el resultado. Esta opción requiere interacción y no procesa lotes automáticamente.").setNegativeButton("Cancelar",null).setPositiveButton("Comenzar",(d,w)->{saveProgress();samsungChapter=chapter;samsungParts=parts;samsungResults.clear();launchSamsungPart();}).show();
 }
 void launchSamsungPart(){
  if(samsungResults.size()>=samsungParts.size())return;
  Intent intent=new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setClassName("com.samsung.android.app.interpreter","com.samsung.android.app.interpreter.translation.view.TranslationActivity");
  intent.putExtra(Intent.EXTRA_PROCESS_TEXT,samsungParts.get(samsungResults.size()));intent.putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,false);
  intent.putExtra("source_language_code","zh-CN");intent.putExtra("target_language_code","en");intent.putExtra("needsTranslatedTextResult",true);
  try{Toast.makeText(this,"Samsung: parte "+(samsungResults.size()+1)+" de "+samsungParts.size(),Toast.LENGTH_SHORT).show();startActivityForResult(intent,432);}catch(android.content.ActivityNotFoundException|SecurityException error){samsungParts.clear();samsungResults.clear();message("No se pudo abrir el traductor de Samsung en este dispositivo.");}
 }
 void samsungResult(int result,Intent data){
  if(samsungParts.isEmpty()||samsungChapter.isEmpty())return;
  CharSequence response=data==null?null:data.getCharSequenceExtra("translatedText");
  if(result!=RESULT_OK||response==null||response.toString().isBlank()){samsungParts.clear();samsungResults.clear();message("Traducción cancelada o sin resultado. No se guardaron cambios.");return;}
  samsungResults.add(response.toString().trim());
  if(samsungResults.size()<samsungParts.size()){launchSamsungPart();return;}
  String translated=String.join("\n\n",samsungResults),selected=samsungChapter;samsungParts.clear();samsungResults.clear();
  ScrollView preview=new ScrollView(this);TextView text=text(translated,16,ink);text.setPadding(dp(20),dp(10),dp(20),dp(10));text.setTextIsSelectable(true);preview.addView(text);LinearLayout previewFrame=new LinearLayout(this);previewFrame.setOrientation(LinearLayout.VERTICAL);previewFrame.addView(preview,new LinearLayout.LayoutParams(-1,Math.min(dp(300),getResources().getDisplayMetrics().heightPixels/3)));
  new AlertDialog.Builder(this).setTitle("Revisar traducción de Samsung").setMessage("Comprueba que el texto esté completo antes de guardarlo. La versión anterior se conservará en el historial.").setView(previewFrame).setNegativeButton("Descartar",null).setPositiveButton("Guardar",(d,w)->{try{store.saveTranslation(selected,new NovelTranslator.Result(translated,"galaxy","samsung-interactive"),null);if(selected.equals(chapter)){english=true;reader(true);}Toast.makeText(this,"Traducción de Samsung guardada",Toast.LENGTH_SHORT).show();}catch(Exception error){message("No se pudo guardar: "+error.getMessage());}}).show();
 }
 void editGlossary(String selected){
  EditText input=new EditText(this);input.setMinLines(5);String glossary=store.glossary(selected);
  if(glossary.isBlank()&&store.bookTitle(selected).contains("哈利"))glossary="哈利 = Harry\n达力 = Dudley\n佩妮 = Petunia\n费农 = Vernon\n德思礼 = Dursley\n古一 = The Ancient One\n至尊法师 = Sorcerer Supreme\n彼得·帕克 = Peter Parker\n梅·帕克 = May Parker";
  input.setText(glossary);new AlertDialog.Builder(this).setTitle("Glosario para Gemini").setMessage("Un término chino y su traducción por línea. Solo se aplica a este libro.").setView(input).setPositiveButton("Guardar",(d,w)->{ContentValues values=new ContentValues();values.put("glossary",input.getText().toString());store.getWritableDatabase().update("books",values,"id=?",new String[]{selected});}).setNegativeButton("Cancelar",null).show();
 }
 void translationVersions(){
  String selected=chapter;ArrayList<String[]> versions=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
  try(Cursor c=store.getReadableDatabase().rawQuery("SELECT translated,title_en,engine,model,saved_at FROM translation_versions WHERE url=? ORDER BY id DESC LIMIT 20",new String[]{selected})){while(c.moveToNext()){versions.add(new String[]{c.getString(0),c.getString(1),c.getString(2),c.getString(3)});labels.add(NovelTranslator.label(c.getString(2))+" · "+android.text.format.DateFormat.format("dd MMM HH:mm",c.getLong(4)));}}
  if(versions.isEmpty()){message("Todavía no hay una versión anterior. Se conservará al volver a traducir este capítulo.");return;}
  new AlertDialog.Builder(this).setTitle("Versiones anteriores").setItems(labels.toArray(new String[0]),(d,index)->{String[] old=versions.get(index);new AlertDialog.Builder(this).setTitle(labels.get(index)).setMessage(old[0]).setPositiveButton("Usar esta versión",(dialog,w)->{store.saveTranslation(selected,new NovelTranslator.Result(old[0],old[2],old[3]),old[1]);reader(true);}).setNegativeButton("Cerrar",null).show();}).show();
 }

 void saveProgress(){if(!"reader".equals(screen)||chapter.isEmpty()||scroll==null)return;int max=Math.max(1,content.getHeight()-scroll.getHeight());ContentValues v=new ContentValues();v.put("last",chapter);v.put("scroll",scroll.getScrollY());store.getWritableDatabase().update("books",v,"id=?",new String[]{book});ContentValues h=new ContentValues();h.put("url",chapter);h.put("book",book);h.put("scroll",scroll.getScrollY());h.put("fraction",Math.min(1.0,(double)scroll.getScrollY()/max));h.put("visited",System.currentTimeMillis());store.getWritableDatabase().insertWithOnConflict("history",null,h,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);}
 void history(){screen="history";base("Tu recorrido","Retoma una historia donde la dejaste");try(Cursor c=store.getReadableDatabase().rawQuery("SELECT h.book,h.url,COALESCE(b.title_en,b.title),COALESCE(c.title_en,c.title),h.fraction,h.visited FROM history h JOIN books b ON h.book=b.id JOIN chapters c ON h.url=c.url WHERE b.archived=0 ORDER BY h.visited DESC LIMIT 100",null)){if(c.getCount()==0)content.addView(text("Empieza un capítulo y aparecerá aquí.",16,muted));while(c.moveToNext()){String id=c.getString(0),url=c.getString(1);LinearLayout item=card();item.addView(text(c.getString(2),18,ink));item.addView(text(c.getString(3),14,muted));item.addView(text(Math.round(c.getDouble(4)*100)+"% del capítulo · "+android.text.format.DateFormat.format("dd MMM, HH:mm",c.getLong(5)),12,muted));item.setOnClickListener(v->{book=id;open(url);});}}}
 String selectedSource(){return getSharedPreferences("sources",MODE_PRIVATE).getString("selected","x");}
 void sourceSelector(){
  String selected=selectedSource();int current=Arrays.asList(NovelSources.KEYS).indexOf(selected);Spinner picker=new Spinner(this);picker.setContentDescription("Fuente de novelas");picker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,NovelSources.NAMES));picker.setSelection(Math.max(0,current));content.addView(text("Fuente de búsqueda",14,muted));content.addView(picker);
  picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){getSharedPreferences("sources",MODE_PRIVATE).edit().putString("selected",NovelSources.KEYS[position]).apply();}});
 }
 void changeSource(String id){startActivityForResult(new Intent(this,SourceChangeActivity.class).putExtra("book",id),434);}
 void explore(){screen="explore";base("Explorar","Busca una nueva historia para tu biblioteca");sourceSelector();EditText input=new EditText(this);input.setHint("Título o autor (inglés o chino)");input.setSingleLine();input.setPadding(dp(14),dp(12),dp(14),dp(12));input.setBackground(shape(Color.WHITE,14));content.addView(input);actions("Buscar en la fuente",()->sourceSearch(input.getText().toString()),"Pegar enlace",this::addLink);section("Sugerencias por tus lecturas");content.addView(text("Coincidencias en títulos de tu biblioteca. La búsqueda se abre en la fuente; puede pedir una verificación.",14,muted));LinkedHashSet<String> words=new LinkedHashSet<>();String[] topics={"哈利","霍格沃茨","魔法","漫威","修仙","斗罗","火影","海贼","诸天","巫师","玄幻","末世"};try(Cursor c=store.getReadableDatabase().rawQuery("SELECT title FROM books WHERE archived=0",null)){while(c.moveToNext())for(String topic:topics)if(c.getString(0).contains(topic))words.add(topic);}for(String word:words){LinearLayout item=card();item.addView(text("Más historias de "+topicName(word),18,ink));item.addView(text("Porque aparece en un título de tu biblioteca",12,muted));item.setOnClickListener(v->sourceSearch(word));}if(words.isEmpty())content.addView(text("Añade libros para recibir sugerencias por sus títulos.",15,muted));}
 String topicName(String word){switch(word){case "哈利":return "Harry Potter";case "霍格沃茨":return "Hogwarts";case "魔法":return "magia";case "漫威":return "Marvel";case "修仙":return "cultivo";case "斗罗":return "Soul Land";case "火影":return "Naruto";case "海贼":return "piratas";case "诸天":return "viajes entre mundos";case "巫师":return "magos";case "玄幻":return "fantasía";case "末世":return "apocalipsis";default:return word;}}
 void sourceSearch(String query){if("s".equals(selectedSource())){startActivityForResult(new Intent(this,SourceBrowserActivity.class).putExtra("source","s").putExtra("query",query),433);return;}String known=SearchResults.knownQuery(query);if(!known.isEmpty()){sourceSearchPage(known);return;}if(query.matches(".*[a-zA-Z].*")){busy("Preparando búsqueda en chino…",()->{Translator t=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(TranslateLanguage.CHINESE).build());try{Tasks.await(t.downloadModelIfNeeded(new DownloadConditions.Builder().build()));String translated=Tasks.await(t.translate(query));runOnUiThread(()->sourceSearchPage(translated));return "";}finally{t.close();}},null);return;}sourceSearchPage(query);}
 void sourceSearchPage(String query){
  if(query.trim().isEmpty()){message("Escribe un título o autor, o pega el enlace del libro.");return;}
  if(NovelSources.freeSource(selectedSource())){startActivityForResult(new Intent(this,FreeSearchActivity.class).putExtra("source",selectedSource()).putExtra("query",query),433);return;}
  screen="source";base("Buscar libros","xszj.org · «"+query.trim()+"»");
  LinearLayout controls=new LinearLayout(this);TextView back=button("← Explorar",this::explore);controls.addView(back,new LinearLayout.LayoutParams(0,-2,1));
  WebView web=new WebView(this);sourceWeb=web;TextView toggle=button("Ver resultados en inglés",()->{});controls.addView(toggle,new LinearLayout.LayoutParams(0,-2,1));content.addView(controls);
  TextView guidance=text("Si la fuente solicita una verificación, complétala aquí. Los resultados se traducirán al aparecer.",14,muted);guidance.setPadding(0,dp(8),0,dp(8));content.addView(guidance);
  LinearLayout results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);results.setVisibility(View.GONE);content.addView(results);
  web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setSupportMultipleWindows(true);web.setWebChromeClient(new WebChromeClient());
  web.setWebViewClient(new WebViewClient(){public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return !"https".equals(r.getUrl().getScheme())||!"xszj.org".equals(r.getUrl().getHost());}
   public void onPageFinished(WebView w,String url){super.onPageFinished(w,url);if(isSourceResults(url))showSearchResults(w,results,guidance,false);}});
  content.addView(web,new LinearLayout.LayoutParams(-1,dp(650)));
  toggle.setOnClickListener(v->{
   if(results.getVisibility()==View.VISIBLE){
    if(activeSearch!=null&&activeSearch.results==results)activeSearch.position=scroll.getScrollY();
    results.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);toggle.setText("Ver resultados en inglés");
    guidance.setText("Completa la verificación de la fuente si aparece, o abre una ficha y usa Añadir este libro.");
   }else showSearchResults(web,results,guidance,true);
  });
  addButton("Añadir libro abierto en la fuente",()->{
   String url=Objects.toString(web.getUrl(),"");
   try{Store.bookId(url);}catch(IllegalArgumentException error){
    message("Abre primero la ficha de un libro en la fuente o elige una tarjeta traducida.");
    return;
   }
   web.stopLoading();
   importBook(url,()->returnToSourceResults(web));
  });
  results.setTag(toggle);web.loadUrl("https://xszj.org/s/?keyword="+Uri.encode(query.trim()));
 }
 private boolean returnToSourceResults(WebView web){
  if(!web.isAttachedToWindow())return false;
  WebBackForwardList history=web.copyBackForwardList();
  int current=history.getCurrentIndex();
  for(int index=current-1;index>=0;index--){
   String visited=history.getItemAtIndex(index).getUrl();
   if(isSourceResults(visited)){
    web.goBackOrForward(index-current);
    return true;
   }
  }
  if(activeSearch!=null){web.loadUrl(activeSearch.url);return true;}
  return false;
 }
 private boolean isSourceResults(String url){return url!=null&&url.startsWith(SearchResults.SOURCE+"/s/");}
 private boolean backToSearchResults(){
  WebView web=sourceWeb;
  if(web==null||web.getVisibility()!=View.VISIBLE)return false;
  String url=web.getUrl();
  if(!isSourceResults(url))return returnToSourceResults(web);
  if(activeSearch==null||!activeSearch.url.equals(url))return false;
  displaySearchResults(web,activeSearch);
  return true;
 }
 void showSearchResults(WebView web,LinearLayout results,TextView guidance,boolean requested){
  String url=web.getUrl();
  if(!isSourceResults(url)){
   if(requested)message("Abre primero los resultados de búsqueda en la fuente.");
   return;
  }
  if(activeSearch!=null&&activeSearch.results==results&&activeSearch.url.equals(url)){
   if(results.getVisibility()!=View.VISIBLE)displaySearchResults(web,activeSearch);
   return;
  }
  String script="""
   (() => {
    if (location.origin !== 'https://xszj.org' || location.pathname !== '/s/') return '';
    return document.querySelector('main')?.outerHTML || '';
   })()
   """;
  web.evaluateJavascript(script,value->{
   if(!"source".equals(screen)||!results.isAttachedToWindow()||!url.equals(web.getUrl()))return;
   try{
    Object decoded=new org.json.JSONTokener(value).nextValue();
    if(!(decoded instanceof String))return;
    SearchResults.Page page=SearchResults.parse((String)decoded,url);
    if(page.status()==SearchResults.Status.VERIFICATION){
     guidance.setText("Completa la verificación de xszj.org para ver las coincidencias.");
     return;
    }
    if(page.status()==SearchResults.Status.UNRECOGNIZED){
     guidance.setText("No se pudo leer la lista de xszj.org. Puedes consultar la página de la fuente.");
     return;
    }
    if(activeSearch!=null&&activeSearch.results==results&&activeSearch.url.equals(url))return;
    cancelSearchRender();
    SearchRender render=new SearchRender(results,guidance,url);
    activeSearch=render;
    results.removeAllViews();
    for(SearchResults.Book match:page.books())render.cards.add(addSearchCard(results,match));
    displaySearchResults(web,render);
    if(!render.cards.isEmpty())render.tasks.add(searchTranslationIo.submit(()->translateSearchCards(render)));
   }catch(org.json.JSONException error){
    guidance.setText("No se pudieron leer los resultados de la fuente.");
   }
  });
 }

 private void displaySearchResults(WebView web,SearchRender render){
  web.setVisibility(View.GONE);
  render.results.setVisibility(View.VISIBLE);
  ((TextView)render.results.getTag()).setText("Volver a la fuente");
  String query=Uri.parse(render.url).getQueryParameter("keyword");
  String term=query==null?"":" para «"+query+"»";
  int size=render.cards.size();
  render.guidance.setText(size==0?"xszj.org no encontró novelas"+term+". Prueba otro título o el nombre en chino.":
   size+(size==1?" coincidencia":" coincidencias")+term+". Traducción al inglés cuando esté disponible.");
  scroll.setOnScrollChangeListener((view,x,y,oldX,oldY)->loadVisibleSearchCards(render));
  for(int i=0;i<Math.min(2,render.cards.size());i++)loadSearchCard(render,render.cards.get(i));
  ScrollView resultsScroll=scroll;
  resultsScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
   @Override public boolean onPreDraw(){
    resultsScroll.getViewTreeObserver().removeOnPreDrawListener(this);
    if(activeSearch==render&&render.results.getVisibility()==View.VISIBLE){
     resultsScroll.scrollTo(0,render.position);
     loadVisibleSearchCards(render);
    }
    return true;
   }
  });
 }

 private SearchCard addSearchCard(LinearLayout results,SearchResults.Book match){
  LinearLayout item=card(results);
  LinearLayout row=new LinearLayout(this);
  item.addView(row,new LinearLayout.LayoutParams(-1,-2));
  FrameLayout coverBox=new FrameLayout(this);
  coverBox.setBackground(shape(0xffe5ece5,10));
  coverBox.setClipToOutline(true);
  LinearLayout.LayoutParams coverSpace=new LinearLayout.LayoutParams(dp(76),dp(105));
  coverSpace.rightMargin=dp(14);
  row.addView(coverBox,coverSpace);
  TextView placeholder=text("Sin portada",12,accent);
  placeholder.setGravity(Gravity.CENTER);
  placeholder.setPadding(dp(4),0,dp(4),0);
  coverBox.addView(placeholder,new FrameLayout.LayoutParams(-1,-1));
  ImageView cover=new ImageView(this);
  cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
  cover.setContentDescription("Portada de "+match.title());
  cover.setVisibility(View.GONE);
  coverBox.addView(cover,new FrameLayout.LayoutParams(-1,-1));

  LinearLayout metadata=new LinearLayout(this);
  metadata.setOrientation(LinearLayout.VERTICAL);
  row.addView(metadata,new LinearLayout.LayoutParams(0,-2,1));
  TextView title=text(match.title(),18,ink);
  title.setTypeface(Typeface.SERIF,Typeface.BOLD);
  title.setMaxLines(3);
  title.setEllipsize(android.text.TextUtils.TruncateAt.END);
  metadata.addView(title);
  TextView original=text(match.title(),12,muted);
  original.setVisibility(View.GONE);
  original.setMaxLines(2);
  original.setEllipsize(android.text.TextUtils.TruncateAt.END);
  metadata.addView(original);
  TextView count=text("Consultando capítulos…",13,accent);
  count.setPadding(0,dp(6),0,dp(6));
  count.setTypeface(null,Typeface.BOLD);
  metadata.addView(count);
  TextView description=text(match.description().isEmpty()?"Sin descripción en la búsqueda":match.description(),14,ink);
  description.setMaxLines(4);
  description.setEllipsize(android.text.TextUtils.TruncateAt.END);
  description.setPadding(0,0,0,dp(8));
  metadata.addView(description);
  Runnable detail=()->{
   Intent intent=new Intent(this,BookDetailsActivity.class).putExtra("url",match.url())
    .putExtra("title",title.getText().toString());
   startActivityForResult(intent,431);
  };
  item.setOnClickListener(v->detail.run());
  item.addView(button("Ver ficha →",detail),new LinearLayout.LayoutParams(-1,-2));
  return new SearchCard(match,item,title,original,count,description,cover,placeholder);
 }

 private void loadVisibleSearchCards(SearchRender render){
  if(activeSearch!=render||render.results.getVisibility()!=View.VISIBLE)return;
  android.graphics.Rect visible=new android.graphics.Rect();
  for(SearchCard card:render.cards){
   if(!card.loading&&card.item.getLocalVisibleRect(visible))loadSearchCard(render,card);
  }
 }

 private void loadSearchCard(SearchRender render,SearchCard card){
  if(card.loading)return;
  card.loading=true;
  render.tasks.add(searchCatalogIo.submit(()->{
   try(Store source=new Store(this)){
    String count=BookDetails.countChapters(source,card.match.number(),12);
    runOnUiThread(()->{if(activeSearch==render)card.count.setText(count);});
    android.graphics.Bitmap bitmap=loadSearchCover(card.match.coverUrl());
    if(bitmap!=null)runOnUiThread(()->{
     if(activeSearch==render){
      card.cover.setImageBitmap(bitmap);
      card.cover.setVisibility(View.VISIBLE);
      card.placeholder.setVisibility(View.GONE);
     }
    });
   }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
  }));
 }

 private android.graphics.Bitmap loadSearchCover(String url){
  if(url.isEmpty()||Thread.currentThread().isInterrupted())return null;
  try{
   org.jsoup.Connection.Response response=org.jsoup.Jsoup.connect(url).referrer(SearchResults.SOURCE)
    .ignoreContentType(true).followRedirects(false).timeout(5000).maxBodySize(768*1024).execute();
   if(response.statusCode()!=200||response.contentType()==null||!response.contentType().startsWith("image/"))return null;
   byte[] bytes=response.bodyAsBytes();
   android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
   options.inJustDecodeBounds=true;
   android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
   if(options.outWidth<1||options.outHeight<1)return null;
   options.inSampleSize=1;
   while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>512)options.inSampleSize*=2;
   options.inJustDecodeBounds=false;
   return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
  }catch(Exception failure){return null;}
 }

 private void translateSearchCards(SearchRender render){
  try(English translator=new English()){
   for(SearchCard card:render.cards){
    if(Thread.currentThread().isInterrupted())return;
    String title=translator.text(card.match.title());
    runOnUiThread(()->{
     if(activeSearch==render&&!title.equals(card.match.title())){
      card.title.setText(title);
      card.original.setVisibility(View.VISIBLE);
     }
    });
    if(!card.match.description().isEmpty()){
     String excerpt=translator.text(card.match.description());
     runOnUiThread(()->{if(activeSearch==render)card.description.setText(excerpt);});
    }
   }
  }catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
  catch(Exception failure){/* The source text stays visible. */}
 }

 private void cancelSearchRender(){
  if(activeSearch==null)return;
  for(Future<?> task:activeSearch.tasks)task.cancel(true);
  activeSearch=null;
 }

 private static final class SearchRender {
  final LinearLayout results;
  final TextView guidance;
  final String url;
  final List<SearchCard> cards=new ArrayList<>();
  final List<Future<?>> tasks=new ArrayList<>();
  int position;
  SearchRender(LinearLayout results,TextView guidance,String url){this.results=results;this.guidance=guidance;this.url=url;}
 }

 private static final class SearchCard {
  final SearchResults.Book match;
  final LinearLayout item;
  final TextView title,original,count,description,placeholder;
  final ImageView cover;
  boolean loading;
  SearchCard(SearchResults.Book match,LinearLayout item,TextView title,TextView original,
      TextView count,TextView description,ImageView cover,TextView placeholder){
   this.match=match;this.item=item;this.title=title;this.original=original;this.count=count;
   this.description=description;this.cover=cover;this.placeholder=placeholder;
  }
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==432){samsungResult(result,data);return;}if(request==434&&result==RESULT_OK){chapter="";if("book".equals(screen))book();else library();return;}if((request==431||request==433)&&result==RESULT_OK&&data!=null){String url=data.getStringExtra("url");if(url!=null)importBook(url,null);}}
 protected void onPause(){saveProgress();super.onPause();}
 protected void onResume(){super.onResume();if(store!=null&&"reader".equals(screen)){saveProgress();reader(true);}}
 protected void onDestroy(){handler.removeCallbacks(ticker);cancelSearchRender();searchCatalogIo.shutdownNow();searchTranslationIo.shutdownNow();super.onDestroy();}
 @Override public void onBackPressed(){
  if(drawerOverlay!=null&&drawerOverlay.getVisibility()==View.VISIBLE){closeMenu();return;}
  if("reader".equals(screen)){saveProgress();book();}
  else if("book".equals(screen)||"archived".equals(screen))library();
  else if("source".equals(screen)){if(!backToSearchResults())explore();}
  else if(!"dashboard".equals(screen))dashboard();
  else super.onBackPressed();
 }
 void translateBookTitle(String id,String original){
  synchronized(translatingBooks){if(!translatingBooks.add(id))return;}
  titleIo.execute(()->{Translator t=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(TranslateLanguage.ENGLISH).build());
   try{Tasks.await(t.downloadModelIfNeeded(new DownloadConditions.Builder().build()));String translated=Tasks.await(t.translate(original)).trim();if(translated.isEmpty())return;ContentValues v=new ContentValues();v.put("title_en",translated);int saved=store.getWritableDatabase().update("books",v,"id=? AND title=?",new String[]{id,original});if(saved==0)return;
    runOnUiThread(()->{if(isFinishing())return;if("library".equals(screen)){TextView name=bookTitleViews.get(id),sub=bookOriginalViews.get(id);if(name!=null&&sub!=null){name.setText(translated);sub.setText(original);}}else if("book".equals(screen)&&id.equals(book)){((TextView)root.getChildAt(0)).setText(translated);((TextView)root.getChildAt(1)).setText(original+"\nCatÃ¡logo Â· toca un capÃ­tulo para leer");}});
   }catch(Exception e){runOnUiThread(()->{if(!isFinishing())Toast.makeText(this,"No se pudo traducir el tÃ­tulo del libro. Se intentarÃ¡ de nuevo al abrirlo.",Toast.LENGTH_LONG).show();});}finally{t.close();translatingBooks.remove(id);}
  });
 }
 void translateTitles(String selectedBook,boolean requested){
  synchronized(translatingTitles){if(!translatingTitles.add(selectedBook)){if(requested)Toast.makeText(this,"Ya se estÃ¡n traduciendo los tÃ­tulos",Toast.LENGTH_SHORT).show();return;}}
  titleIo.execute(()->{Translator t=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(TranslateLanguage.ENGLISH).build());int count=0;
   try {try(Cursor check=store.getReadableDatabase().rawQuery("SELECT count(*) FROM chapters WHERE book=? AND (title_en IS NULL OR title_en='')",new String[]{selectedBook})){check.moveToFirst();if(check.getInt(0)==0){if(requested)runOnUiThread(()->Toast.makeText(this,"Los tÃ­tulos ya estÃ¡n traducidos",Toast.LENGTH_SHORT).show());return;}}
    Tasks.await(t.downloadModelIfNeeded(new DownloadConditions.Builder().build()));
    java.util.ArrayList<String[]> items=new java.util.ArrayList<>();try(Cursor c=store.getReadableDatabase().rawQuery("SELECT url,title FROM chapters WHERE book=? AND (title_en IS NULL OR title_en='') ORDER BY ord",new String[]{selectedBook})){while(c.moveToNext())items.add(new String[]{c.getString(0),c.getString(1)});}
    for(String[] item:items){String translated=Tasks.await(t.translate(item[1])).trim();if(translated.isEmpty())continue;ContentValues v=new ContentValues();v.put("title_en",translated);store.getWritableDatabase().update("chapters",v,"url=? AND title=?",new String[]{item[0],item[1]});count++;
     runOnUiThread(()->{if(isFinishing()||!selectedBook.equals(book))return;if("book".equals(screen)){TextView row=titleRows.get(item[0]);if(row!=null){String old=row.getText().toString();int suffix=old.indexOf("   Â·  guardado");row.setText(translated+(suffix>=0?old.substring(suffix):""));}}else if("reader".equals(screen)&&english&&item[0].equals(chapter)){((TextView)root.getChildAt(0)).setText(translated);}});
    }
    if(requested){int done=count;runOnUiThread(()->{if(!isFinishing())Toast.makeText(this,done+" tÃ­tulos traducidos y guardados",Toast.LENGTH_LONG).show();});}
   }catch(Exception e){runOnUiThread(()->{if(!isFinishing())Toast.makeText(this,"No se pudieron traducir todos los tÃ­tulos. Puedes reintentarlo.",Toast.LENGTH_LONG).show();});}finally{t.close();translatingTitles.remove(selectedBook);}
  });
 }

}
