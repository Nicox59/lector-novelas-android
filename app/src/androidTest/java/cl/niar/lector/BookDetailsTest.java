package cl.niar.lector;

import android.test.AndroidTestCase;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import java.util.LinkedHashMap;
import java.util.List;

public class BookDetailsTest extends AndroidTestCase {
 public void testMetadataAndMissingFields(){
  Document doc=Jsoup.parse("<div id='info'><h1>故事</h1><p>作者：<a>作者名</a></p><p>状态：完本</p><p>最新章节：<a rel='chapter'>第3章 结束</a></p><p>最后更新：2025-11-30 23:08 +0800 HKT</p></div><div id='intro'>第一段<br>第二段</div>","https://xszj.org/b/123");
  BookDetails d=BookDetails.parse(doc);assertEquals("故事",d.title);assertEquals("作者名",d.author);assertEquals("完本",d.status);assertTrue(d.updated.contains("+0800"));assertEquals("第3章 结束",d.latest);assertTrue(d.description.contains("第一段"));assertEquals("Finalizada (según la fuente)",BookDetails.statusLabel(d.status));
  BookDetails missing=BookDetails.parse(Jsoup.parse("<h1>Book</h1>"));assertEquals("",missing.description);assertEquals("No indicado por la fuente",BookDetails.statusLabel(missing.status));
  assertTrue(BookDetails.statusLabel("连载","第20章（大结局）").contains("indica final"));
 }
 public void testCatalogCountsUniqueChaptersAndRejectsOtherBooks(){
  String root="https://xszj.org/b/123/cs/1";
  Document first=Jsoup.parse("<select><option value='/b/123/cs/1'>1</option><option value='/b/123/cs/2'>2</option><option value='https://example.org/b/123/cs/3'>3</option></select><a rel='chapter' href='/b/123/c/1'>one</a><a rel='chapter' href='/b/123/c/1'>duplicate</a><a rel='chapter' href='/b/999/c/2'>other book</a>",root);
  Document second=Jsoup.parse("<ul><li><a href='/b/123/c/2'>two</a></li><li><a href='/b/123/c/1'>duplicate</a></li><li><a href='https://example.org/b/123/c/3'>external</a></li></ul>","https://xszj.org/b/123/cs/2");
  assertEquals(2,BookDetails.catalogPages(first,"123").size());
  LinkedHashMap<String,String> chapters=new LinkedHashMap<>();
  BookDetails.addChapterLinks(first,"123",chapters);
  BookDetails.addChapterLinks(second,"123",chapters);
  assertEquals(List.of("one","two"),List.copyOf(chapters.values()));
 }
 public void testMetadataFromCurrentSourceFormat(){
  Document doc=Jsoup.parse("""
   <meta property="og:novel:author" content="作者名">
   <meta property="og:novel:status" content="连载">
   <meta property="og:novel:update_time" content="2025-11-30 23:08">
   <meta property="og:novel:latest_chapter_name" content="第3章 结束">
   <h1>故事</h1>
   """);
  BookDetails details=BookDetails.parse(doc);
  assertEquals("作者名",details.author);
  assertEquals("连载",details.status);
  assertEquals("2025-11-30 23:08",details.updated);
  assertEquals("第3章 结束",details.latest);
 }
}
