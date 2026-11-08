package cl.niar.lector;

import android.test.AndroidTestCase;

public class SearchResultsParsingTest extends AndroidTestCase {
 private static final String URL="https://xszj.org/s/?keyword=test";

 public void testSearchWithoutMatchesIgnoresRecommendations(){
  SearchResults.Page page=SearchResults.parse("""
   <main><section class="card"><ol><li>没有找到相关小说，换个关键词试试吧</li></ol></section>
   <section class="card" aria-labelledby="sec-rec"><ul><li>
   <a href="/b/303270" title="干涸地">干涸地</a></li></ul></section></main>
   """,URL);
  assertEquals(SearchResults.Status.EMPTY,page.status());
  assertTrue(page.books().isEmpty());
  assertEquals("圣斗士",SearchResults.knownQuery(" Saint  Seiya "));
 }

 public void testKeepsTitleExcerptAndCoverSeparate(){
  SearchResults.Page page=SearchResults.parse("""
   <main><section class="card"><ol><li>
   <a href="/b/22203" title="从圣域开始的圣斗士生活">
   <img src="/static/cover.jpg"><h2>从圣域开始的<mark>圣斗士</mark>生活</h2>
   <p class="line-clamp-2">一名老人出现了。</p><p><time>21-07-12</time></p>
   </a></li></ol></section></main>
   """,URL);
  SearchResults.Book match=page.books().get(0);
  assertEquals("从圣域开始的圣斗士生活",match.title());
  assertEquals("一名老人出现了。",match.description());
  assertEquals("https://xszj.org/static/cover.jpg",match.coverUrl());
  assertEquals("https://xszj.org/b/22203",match.url());
 }
}
