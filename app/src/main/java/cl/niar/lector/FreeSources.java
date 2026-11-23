package cl.niar.lector;

import org.jsoup.nodes.*;
import java.util.*;
import java.util.regex.*;

/** Piaotia's public book pages, complete catalog, and full chapter bodies. */
final class FreeSources {
 record Match(String id,String title,String author) {}
 record SearchPage(List<Match> books,int page,int pages) {}
 static String searchUrl(String query,int page){
  try{return "https://www.piaotia.com/modules/article/search.php?searchtype=articlename&searchkey="+java.net.URLEncoder.encode(query,"GBK")+"&page="+page;}catch(Exception e){throw new IllegalArgumentException("No se pudo preparar la búsqueda.");}
 }
 static BookDetails details(Document doc)throws Exception{
  Element title=doc.selectFirst(".centerm h1,h1");if(title==null||title.text().isBlank())throw new Exception("Piaotia no mostró la ficha del libro.");
  String author="",status="",updated="",latest="",description="";
  for(Element td:doc.select("td")){
   String text=td.text().replace('\u00a0',' ').replaceAll("\\s+","");
   if(text.startsWith("作者："))author=text.substring(3);
   if(text.startsWith("最后更新："))updated=text.substring(5);
   if(text.startsWith("文章状态："))status=text.substring(5);
  }
  for(Element field:doc.select("span.hottext")){
   if(field.text().contains("最新章节")){Element next=field.nextElementSibling();if(next!=null&&next.tagName().equals("a"))latest=next.text();}
   if(field.text().contains("内容简介")){
    StringBuilder text=new StringBuilder();for(Node n=field.nextSibling();n!=null;n=n.nextSibling()){
     if(n instanceof TextNode)text.append(((TextNode)n).text());else if(n instanceof Element){Element el=(Element)n;if(el.tagName().equals("br"))text.append('\n');else if(!List.of("script","style","table","form").contains(el.tagName()))text.append(el.text());}
    }description=text.toString().trim();
   }
  }
  return new BookDetails(title.text().trim(),author,status,updated,latest,description);
 }
 static LinkedHashMap<String,String> chapterLinks(Document doc,String sourceId)throws Exception{
  Element list=doc.selectFirst(".centent");if(list==null)throw new Exception("Piaotia no mostró la lista completa de capítulos.");LinkedHashMap<String,String> result=new LinkedHashMap<>();
  for(Element link:list.select("li a[href]")){String url=link.absUrl("href");String[] ids=NovelSources.freeChapterIds(url);if(ids!=null&&ids[0].equals(sourceId)&&!link.text().isBlank())result.putIfAbsent(url,link.text().trim());}
  if(result.isEmpty())throw new Exception("El catálogo está vacío o cambió de formato.");return result;
 }
 static NovelSources.Catalog catalog(Store store,String sourceId)throws Exception{
  BookDetails info=details(store.fetch(NovelSources.bookUrl(sourceId)));String url=NovelSources.catalogUrl(sourceId);Document doc=store.fetch(url);Element title=doc.selectFirst(".title h1");
  if(title==null||!NovelSources.normalized(title.text().replaceFirst("最新章节$","")).equals(NovelSources.normalized(info.title)))throw new Exception("El catálogo no corresponde a la ficha del libro.");
  LinkedHashMap<String,String> chapters=chapterLinks(doc,sourceId);List<NovelSources.Chapter> rows=new ArrayList<>();chapters.forEach((address,name)->rows.add(new NovelSources.Chapter(address,name,false)));return new NovelSources.Catalog(sourceId,info,List.copyOf(rows));
 }
 static SearchPage search(Document doc,String source,int page)throws Exception{
  List<Match> result=new ArrayList<>();Set<String> seen=new HashSet<>();String direct=NovelSources.freeBookId(doc.location());
  if(direct!=null){BookDetails info=details(doc);return new SearchPage(List.of(new Match(direct,info.title,info.author)),1,1);}
  Element table=doc.selectFirst("table.grid");if(table==null)throw new Exception("Piaotia no mostró resultados reconocibles. Revisa la conexión o la verificación en la fuente.");
  for(Element row:table.select("tr")){
   Element link=row.selectFirst("td a[href*=/bookinfo/]");if(link==null)continue;String id=NovelSources.freeBookId(link.absUrl("href"));if(id==null||!seen.add(id))continue;
   var columns=row.select("td");String author=columns.size()>2?columns.get(2).text():"";result.add(new Match(id,link.text().trim(),author));
  }
  int pages=page;for(Element link:doc.select(".pagelink a[href]")){Matcher m=Pattern.compile("(?:[?&])page=(\\d+)").matcher(link.absUrl("href"));if(m.find())pages=Math.max(pages,Integer.parseInt(m.group(1)));}
  return new SearchPage(List.copyOf(result),page,pages);
 }
 static String download(Store store,String url)throws Exception{
  String[] ids=NovelSources.freeChapterIds(url);if(ids==null)throw new Exception("Enlace de capítulo no permitido.");Document doc=store.fetch(url);Element title=doc.selectFirst("h1 a[href]"),top=doc.selectFirst(".toplink"),bottom=doc.selectFirst(".bottomlink");
  if(title==null||!ids[0].equals(NovelSources.freeBookId(title.absUrl("href")))||top==null||bottom==null||top.parent()!=bottom.parent())throw new Exception("No se pudo verificar el capítulo completo de Piaotia.");
  if(top.text().contains("下一页")||bottom.text().contains("下一页"))throw new Exception("La fuente dividió este capítulo; no se guardó incompleto.");
  Element body=new Element("div");boolean complete=false;
  for(Node node=top.nextSibling();node!=null;node=node.nextSibling()){if(node==bottom){complete=true;break;}body.appendChild(node.clone());}
  if(!complete)throw new Exception("No se encontró el final del capítulo; no se guardó incompleto.");
  body.select("script,style,table,iframe,ins,form,.guild,.Commenddiv").remove();body.select("br").after("\n");body.select("p").before("\n\n");String text=body.wholeText().replace('\u00a0',' ').trim();
  if(text.length()<100)throw new Exception("El capítulo está vacío o bloqueado; no se guardó.");return text;
 }
}
