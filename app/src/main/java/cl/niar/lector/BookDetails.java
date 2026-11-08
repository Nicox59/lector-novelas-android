package cl.niar.lector;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.regex.Pattern;

/** Read-only information shown before a book is added to the library. */
final class BookDetails {
 final String title,author,status,updated,latest,description;
 BookDetails(String title,String author,String status,String updated,String latest,String description){this.title=title;this.author=author;this.status=status;this.updated=updated;this.latest=latest;this.description=description;}
 static BookDetails parse(Document doc){
  Element h=doc.selectFirst("#info h1, h1");String title=h==null?"":h.text().trim();
  String author="",status="",updated="",latest="";
  for(Element p:doc.select("#info p")){
   String value=p.text().trim();
   if(value.startsWith("作者：")||value.startsWith("作者:"))author=value.substring(3).trim();
   if(value.startsWith("状态：")||value.startsWith("状态:"))status=value.substring(3).trim();
   if(value.startsWith("最后更新：")||value.startsWith("最后更新:"))updated=value.substring(5).trim();
   if(value.startsWith("更新时间：")||value.startsWith("更新时间:"))updated=value.substring(5).trim();
   if(value.startsWith("最新章节：")||value.startsWith("最新章节:"))latest=value.substring(5).trim();
  }
  if(latest.isEmpty()){Element a=doc.selectFirst(".lastchapter a[rel=chapter]");if(a!=null)latest=a.text().trim();}
  if(author.isEmpty())author=meta(doc,"og:novel:author");
  if(status.isEmpty())status=meta(doc,"og:novel:status");
  if(updated.isEmpty())updated=meta(doc,"og:novel:update_time");
  if(latest.isEmpty())latest=meta(doc,"og:novel:latest_chapter_name");
  Element intro=doc.selectFirst("#intro");String description=intro==null?"":intro.wholeText().trim();
  if(description.isEmpty()){Element meta=doc.selectFirst("meta[name=description]");if(meta!=null)description=meta.attr("content").trim();}
  return new BookDetails(title,author,status,updated,latest,description);
 }
 private static String meta(Document doc,String property){
  Element tag=doc.selectFirst("meta[property="+property+"]");
  return tag==null?"":tag.attr("content").trim();
 }
 static LinkedHashSet<String> catalogPages(Document doc,String number){
  LinkedHashSet<String> result=new LinkedHashSet<>();result.add("https://xszj.org/b/"+number+"/cs/1");
  String pattern="https://xszj\\.org/b/"+number+"/cs/\\d+";
  for(Element option:doc.select("option[value]")){String url=option.absUrl("value");if(url.matches(pattern))result.add(url);}
  return result;
 }
 static void addChapterLinks(Document doc,String number,Map<String,String> chapters){
  Pattern chapterUrl=Pattern.compile(Pattern.quote("https://xszj.org/b/"+number+"/c/")+"\\d+");
  for(Element link:doc.select("a[href]")){
   String url=link.absUrl("href");
   String title=link.text().trim();
   if(chapterUrl.matcher(url).matches()&&!title.isEmpty())chapters.putIfAbsent(url,title);
  }
 }
 static String countChapters(Store store,String number,int maxPages)throws InterruptedException{
  String firstUrl="https://xszj.org/b/"+number+"/cs/1";
  LinkedHashMap<String,String> chapters=new LinkedHashMap<>();
  boolean complete=true;
  try{
   Document first=store.fetch(firstUrl);
   int loaded=0;
   for(String page:catalogPages(first,number)){
    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    if(loaded>=maxPages){complete=false;break;}
    LinkedHashMap<String,String> part=new LinkedHashMap<>();
    addChapterLinks(page.equals(firstUrl)?first:store.fetch(page),number,part);
    if(part.isEmpty()){complete=false;break;}
    part.forEach(chapters::putIfAbsent);
    loaded++;
   }
  }catch(InterruptedException interrupted){throw interrupted;}
  catch(Exception failure){complete=false;}
  if(chapters.isEmpty())return "Capítulos sin confirmar";
  return (complete?"":"Al menos ")+chapters.size()+(chapters.size()==1?" capítulo":" capítulos");
 }
 static String statusLabel(String raw){
  if(raw==null||raw.isBlank())return "No indicado por la fuente";
  if(raw.contains("连载"))return "En publicación (según la fuente)";
  if(raw.contains("完本")||raw.contains("完结")||raw.contains("已完结"))return "Finalizada (según la fuente)";
  return raw;
 }
 static String statusLabel(String raw,String latest){
  String label=statusLabel(raw);
  if(raw!=null&&raw.contains("连载")&&latest!=null&&(latest.contains("大结局")||latest.contains("完结")))return label+"; el último capítulo indica final";
  return label;
 }
}
