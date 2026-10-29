package cl.niar.lector;

/** A chapter title must never become a second, generated chapter. */
final class TranslationTitles {
 static boolean valid(String source,String translated){
  if(source==null||translated==null||translated.isBlank())return false;
  String value=translated.trim();
  int limit=Math.min(300,Math.max(100,source.codePointCount(0,source.length())*8));
  return value.length()<=limit&&value.indexOf('\n')<0&&value.indexOf('\r')<0;
 }
 static String display(String source,String translated){return valid(source,translated)?translated.trim():source;}
 static String require(String source,String translated){
  if(!valid(source,translated))throw new IllegalArgumentException("El título traducido no es válido. No se guardó ningún cambio del capítulo.");
  return translated.trim();
 }
}
