package cl.niar.lector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

final class SearchResults {
 static final String SOURCE="https://xszj.org";
 private static final Pattern BOOK_URL=Pattern.compile("https://xszj\\.org/b/(\\d+)/?");
 enum Status { MATCHES, EMPTY, VERIFICATION, UNRECOGNIZED }
 record Book(String number,String title,String description,String coverUrl) {
  String url(){return SOURCE+"/b/"+number;}
 }
 record Page(Status status,List<Book> books) {}

 static String knownQuery(String query){
  String normalized=query.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
  return switch(normalized){
   case "saint seiya","caballeros del zodiaco","los caballeros del zodiaco","caballeros del zodíaco","los caballeros del zodíaco" -> "圣斗士";
   default -> "";
  };
 }

 static Page parse(String html,String url){
  Element main=Jsoup.parse(html,url).selectFirst("main");
  if(main==null)return new Page(Status.UNRECOGNIZED,new ArrayList<>());
  if(main.selectFirst("form input[name=code]")!=null)return new Page(Status.VERIFICATION,new ArrayList<>());
  // The search result list is ordered. Recommendations are a separate unordered list.
  Element list=main.selectFirst("section.card > ol");
  if(list==null)return new Page(Status.UNRECOGNIZED,new ArrayList<>());
  List<Book> books=new ArrayList<>();
  Set<String> seen=new HashSet<>();
  for(Element link:list.select("li > a[href]")){
   Matcher address=BOOK_URL.matcher(link.absUrl("href"));
   if(!address.matches())continue;
   String title=link.attr("title").trim();
   if(title.isEmpty())title=text(link.selectFirst("h2, h3"));
   if(title.isEmpty()||!seen.add(address.group(1)))continue;
   String description=text(link.selectFirst("p.line-clamp-2"));
   Element image=link.selectFirst("img[src], img[data-src]");
   String cover=image==null?"":image.absUrl(image.hasAttr("data-src")?"data-src":"src");
   boolean fromSource=cover.startsWith(SOURCE+"/")||cover.startsWith("https://cdn.tongjiba.top/image/");
   if(!fromSource||cover.contains("/nocover."))cover="";
   books.add(new Book(address.group(1),title,description,cover));
   if(books.size()>=50)break;
  }
  Status status=!books.isEmpty()?Status.MATCHES:list.text().contains("没有找到相关小说")?Status.EMPTY:Status.UNRECOGNIZED;
  return new Page(status,books);
 }

 private static String text(Element element){return element==null?"":element.text().trim();}
}
