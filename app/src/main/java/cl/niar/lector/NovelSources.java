package cl.niar.lector;

import java.net.URI;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Canonical identities shared by browsing, catalog refresh, and offline downloads. */
final class NovelSources {
 static final String[] NAMES={"xszj.org","Piaotia · piaotia.com","69shuba · por enlace"};
 static final String[] KEYS={"x","p","s"};
 record Chapter(String url,String title,boolean locked) {}
 record Catalog(String sourceId,BookDetails details,List<Chapter> chapters) {}
 private static final Pattern HEADER=Pattern.compile("^(?:第([0-9０-９零〇一二两三四五六七八九十百千万]+)[章回節节掌]|(?i:chapter)\\s*(\\d+))\\s*[:：.、-]?\\s*");
 static boolean freeSource(String id){return id.startsWith("p");}
 static String host(String key){return key.startsWith("p")?"www.piaotia.com":key.startsWith("x")?"xszj.org":"www.69shuba.com";}
 static boolean piaotiaHost(String host){return "www.piaotia.com".equals(host)||"piaotia.com".equals(host);}
 static String freeBookId(String url){
  try{URI u=URI.create(url.trim());if(!piaotiaHost(u.getHost())||!"https".equals(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1)return null;
   Matcher m=Pattern.compile("/(?:bookinfo/(\\d+)/(\\d+)\\.html|html/(\\d+)/(\\d+)/)").matcher(u.getPath());if(!m.matches())return null;
   String group=m.group(1)==null?m.group(3):m.group(1),id=m.group(2)==null?m.group(4):m.group(2);return Long.parseLong(group)==Long.parseLong(id)/1000?"p"+id:null;
  }catch(Exception e){return null;}
 }
 static String[] freeChapterIds(String url){
  try{URI u=URI.create(url);if(!piaotiaHost(u.getHost())||!"https".equals(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1)return null;
   Matcher m=Pattern.compile("/html/(\\d+)/(\\d+)/(\\d+)\\.html").matcher(u.getPath());return m.matches()&&Long.parseLong(m.group(1))==Long.parseLong(m.group(2))/1000?new String[]{"p"+m.group(2),m.group(3),"1"}:null;
  }catch(Exception e){return null;}
 }
 static String label(String id){return id.startsWith("p")?"Piaotia · piaotia.com":id.startsWith("x")?"xszj.org":"69shuba";}
 static String bookUrl(String id){return id.startsWith("p")?"https://www.piaotia.com/bookinfo/"+(Long.parseLong(id.substring(1))/1000)+"/"+id.substring(1)+".html":id.startsWith("x")?"https://xszj.org/b/"+id.substring(1):"https://www.69shuba.com/book/"+id+"/";}
 static String catalogUrl(String id){return "https://www.piaotia.com/html/"+(Long.parseLong(id.substring(1))/1000)+"/"+id.substring(1)+"/";}
 static String normalized(String value){return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC).replaceAll("[\\p{P}\\p{Z}\\s]","").toLowerCase(Locale.ROOT);}
 static int chapterNumber(String title){
  Matcher m=HEADER.matcher(Normalizer.normalize(title,Normalizer.Form.NFKC));if(!m.find())return -1;
  String n=m.group(1)==null?m.group(2):m.group(1);try{return Integer.parseInt(n);}catch(NumberFormatException ignored){}
  int total=0,section=0,digit=0;String chars="零一二三四五六七八九";
  for(char ch:n.toCharArray()){
   int d=chars.indexOf(ch);if(d>=0){digit=d;continue;}if(ch=='〇'){digit=0;continue;}if(ch=='两'){digit=2;continue;}
   int unit=ch=='十'?10:ch=='百'?100:ch=='千'?1000:ch=='万'?10000:0;if(unit==0)return -1;
   if(unit==10000){total+=(section+digit)*unit;section=0;}else section+=(digit==0?1:digit)*unit;digit=0;
  }return total+section+digit;
 }
 static String chapterKey(String title){title=Normalizer.normalize(title,Normalizer.Form.NFKC);Matcher m=HEADER.matcher(title);if(!m.find())return "";int n=chapterNumber(title);String name=normalized(title.substring(m.end()));return n>0&&!name.isEmpty()?n+":"+name:"";}
}
