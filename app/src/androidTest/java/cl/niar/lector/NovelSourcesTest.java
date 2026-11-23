package cl.niar.lector;

import android.test.AndroidTestCase;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import java.util.*;

public class NovelSourcesTest extends AndroidTestCase {
 public void testBookUrlsAndImpersonatedHosts(){
  assertEquals("p11526",Store.bookId("https://www.piaotia.com/bookinfo/11/11526.html"));assertEquals("p11526",Store.bookId("https://piaotia.com/html/11/11526/"));
  assertEquals("x123",Store.bookId("https://xszj.org/b/123"));assertEquals("123",Store.bookId("https://www.69shuba.com/book/123.htm"));
  for(String bad:List.of("https://www.piaotia.com.evil.test/bookinfo/11/11526.html","https://www.piaotia.com@evil.test/bookinfo/11/11526.html","http://www.piaotia.com/bookinfo/11/11526.html","https://www.piaotia.com:443/bookinfo/11/11526.html","https://www.piaotia.com/html/11/11526/8176708.html","https://www.webnovel.com/book/123","https://www.piaotia.com/bookinfo/99/11526.html")){
   try{Store.bookId(bad);fail(bad);}catch(IllegalArgumentException expected){}
  }
 }
 public void testChineseNumbersAndChapterIdentity(){
  assertEquals(11,NovelSources.chapterNumber("第十一章母亲"));assertEquals(103,NovelSources.chapterNumber("第一百零三章 她回来了"));assertEquals(2310,NovelSources.chapterNumber("第二千三百一十章 归来"));
  assertEquals(NovelSources.chapterKey("第11章 母亲"),NovelSources.chapterKey("第十一章母亲"));assertFalse(NovelSources.chapterKey("第11章 月黑风高杀人夜").equals(NovelSources.chapterKey("第十一章母亲")));assertEquals("",NovelSources.chapterKey("Chapter 11"));
  List<NovelSources.Chapter> repeated=List.of(new NovelSources.Chapter("a","第1章 开始",false),new NovelSources.Chapter("b","第一章开始",false));assertTrue(SourceChanges.uniqueKeys(repeated).isEmpty());
 }
 public void testCatalogExcludesLatestRecommendationsOtherBooksAndOtherDomains()throws Exception{
  String html="<a href='/html/0/456/99.html'>Latest</a><div class=centent><li><a href='20.html'>第1章开始</a></li><li><a href='10.html'>第2章继续</a></li><li><a href='20.html'>duplicate</a></li><li><a href='/html/0/999/30.html'>Other book</a></li><li><a href='https://evil.test/html/0/456/40.html'>External</a></li></div>";
  var links=FreeSources.chapterLinks(Jsoup.parse(html,"https://www.piaotia.com/html/0/456/"),"p456");assertEquals(List.of("第1章开始","第2章继续"),List.copyOf(links.values()));
 }
 public void testSearchDoesNotPresentRecommendationsAsMatches()throws Exception{
  String html="<table class=grid><tr><td><a href='/bookinfo/0/456.html'>故事</a></td><td>Latest</td><td>作家</td></tr></table><a href='/bookinfo/0/999.html'>推荐</a><div class=pagelink><a href='?page=2'>Next</a></div>";
  var page=FreeSources.search(Jsoup.parse(html,"https://www.piaotia.com/modules/article/search.php?q=story"),"p",1);assertEquals(1,page.books().size());assertEquals("故事",page.books().get(0).title());assertEquals("作家",page.books().get(0).author());assertEquals(2,page.pages());
  assertTrue(FreeSources.search(Jsoup.parse("<table class=grid><tr><th>文章名称</th></tr></table><a href='/bookinfo/0/999.html'>推荐</a>","https://www.piaotia.com/"),"p",1).books().isEmpty());
 }
 public void testChapterBoundariesExcludeAdsAndRejectIncompletePages()throws Exception{
  Map<String,Document> pages=new HashMap<>();String first="https://www.piaotia.com/html/0/456/1.html";
  String html="<h1><a href='/bookinfo/0/456.html'>故事</a>第一章</h1><div class=toplink>上一章 返回目录 下一章</div><table><tr><td>Advert</td></tr></table>"+"first paragraph ".repeat(12)+"<br>"+"last paragraph ".repeat(12)+"<script>other chapter</script><div class=bottomlink>上一章 返回目录 下一章</div><p>Unrelated footer</p>";
  pages.put(first,Jsoup.parse(html,first));
  try(Store store=new Store(getContext()){@Override Document fetch(String url)throws Exception{Document d=pages.get(url);if(d==null)throw new Exception("Unexpected fetch: "+url);return d;}}){
   String text=FreeSources.download(store,first);assertTrue(text.contains("first paragraph"));assertTrue(text.contains("last paragraph"));assertFalse(text.contains("Advert"));assertFalse(text.contains("Unrelated footer"));assertFalse(text.contains("other chapter"));
   pages.put(first,Jsoup.parse(html.replace("class=bottomlink","class=missing"),first));try{FreeSources.download(store,first);fail("Saved incomplete chapter");}catch(Exception expected){assertTrue(expected.getMessage().contains("verificar"));}
  }
 }
}
