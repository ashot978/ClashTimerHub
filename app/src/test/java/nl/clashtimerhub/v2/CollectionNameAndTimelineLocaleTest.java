package nl.clashtimerhub.v2;
import org.junit.Test;
import static org.junit.Assert.*;
public class CollectionNameAndTimelineLocaleTest {
 @Test public void cleanupCatalogNames(){
  assertEquals("A Piece of Birthday Cake",SyncCatalog.cleanDisplayName("\\qA Piece of Birthday Cake\\q"));
  assertEquals("A Piece of Birthday Cake",SyncCatalog.cleanDisplayName("\\\\qA Piece of Birthday Cake\\\\q"));
  assertEquals("Amber Hot Streak",SyncCatalog.cleanDisplayName("Amber Hot Streak"));
  assertEquals("",SyncCatalog.cleanDisplayName(null));
 }
 @Test public void englishTimelineReadyMessage(){
  assertEquals("✓ Ready · sync again",I18n.toEnglish("✓ Klaar · nog synchroniseren"));
  assertEquals("Pets",I18n.toEnglish("Huisdieren"));
  assertEquals("Timeline · All accounts",I18n.toEnglish("Tijdlijn · Alle accounts"));
 }
}
