package nl.clashtimerhub.v2;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class CategoryControlsTest {
 @Test public void existingUpgradeNotificationsRetainDefaults(){
  assertTrue(CategoryNotificationSettings.defaultEnabled(CategoryNotificationSettings.HOME_BUILDERS));
  assertTrue(CategoryNotificationSettings.defaultEnabled(CategoryNotificationSettings.HOME_RESEARCH));
  assertTrue(CategoryNotificationSettings.defaultEnabled(CategoryNotificationSettings.HOME_PETS));
  assertFalse(CategoryNotificationSettings.defaultEnabled(CategoryNotificationSettings.BB_BUILDERS));
  assertFalse(CategoryNotificationSettings.defaultEnabled(CategoryNotificationSettings.BB_RESEARCH));
 }
 @Test public void villagesHaveDistinctNotificationKeys(){
  assertNotEquals(CategoryNotificationSettings.key(CategoryNotificationSettings.HOME_BUILDERS),
   CategoryNotificationSettings.key(CategoryNotificationSettings.BB_BUILDERS));
  assertNotEquals(CategoryNotificationSettings.key(CategoryNotificationSettings.HOME_RESEARCH),
   CategoryNotificationSettings.key(CategoryNotificationSettings.BB_RESEARCH));
 }
 @Test public void hiddenCategoriesCannotWinOrIncreaseActionCount(){
  AllTimersTestData.Account a=new AllTimersTestData.Account("A");
  a.builderAt=101L;a.labAt=102L;a.petAt=103L;a.helperNext=104L;
  a.ready=5;a.labReady=2;
  boolean[] visible={false,true,false,false};
  assertEquals(2,AllTimersWidgetSettings.actionableCount(a,visible));
  assertTrue(NextTimerHighlight.find(Arrays.asList(a),visible,100L)
   .matches("A",AllTimersWidgetSettings.LAB,102L));
 }
 @Test public void visibleBuilderBaseTimersParticipateIndependently(){
  AllTimersTestData.Account a=new AllTimersTestData.Account("A");
  a.builderAt=101;a.bbBuilderAt=110;a.clockAt=120;a.ready=9;a.bbBuilderReady=2;
  boolean[] onlyBuilderBase={false,false,false,false,true,true,true,true};
  assertEquals(2,AllTimersWidgetSettings.actionableCount(a,onlyBuilderBase));
  assertTrue(NextTimerHighlight.find(Arrays.asList(a),onlyBuilderBase,100).matches("A",AllTimersWidgetSettings.BB_BUILDERS,110));
  assertFalse(AllTimersWidgetSettings.villageVisible(onlyBuilderBase,0));
  assertTrue(AllTimersWidgetSettings.villageVisible(onlyBuilderBase,1));
 }

 @Test public void wideCombinedKeepsStandaloneHomeAndUsesTwoTightRows(){
  boolean[] home={true,true,true,true,false,false,false,false};
  boolean[] both={true,true,true,true,true,true,true,true};
  assertEquals(31,AllTimersWidgetSettings.accountRowDp(home,2));
  assertEquals(41,AllTimersWidgetSettings.accountRowDp(both,2));
  assertTrue(AllTimersWidgetSettings.builderBaseRowVisible(both,true,0));
  assertFalse(AllTimersWidgetSettings.builderBaseRowVisible(both,true,1));
 }
 @Test public void compactRowsStayReadableAndHiddenBuilderBaseRowsCollapse(){
  boolean[] both={true,true,true,true,true,true,true,true};
  assertEquals(45+40+1,AllTimersWidgetSettings.accountRowDp(both,1));
  assertEquals(65+40+1,AllTimersWidgetSettings.accountRowDp(both,0));
  assertEquals(41,AllTimersWidgetSettings.accountRowDp(both,2,true));
  boolean[] gemOnly={false,false,false,false,false,false,false,true};
  assertFalse(AllTimersWidgetSettings.builderBaseRowVisible(gemOnly,false,0));
  assertTrue(AllTimersWidgetSettings.builderBaseRowVisible(gemOnly,false,1));
  assertEquals(41,AllTimersWidgetSettings.accountRowDp(gemOnly,1));
 }
 @Test public void floatingControlsHaveIndependentKeys(){
  assertEquals("floatingEnabled",FloatingControls.key(false));
  assertEquals("floatingGemEnabled",FloatingControls.key(true));
  assertNotEquals(FloatingControls.key(false),FloatingControls.key(true));
 }

 @Test public void wideBuilderBaseColumnsFollowEveryHomeVillageOrder(){
  String l=AllTimersWidgetSettings.LAB,p=AllTimersWidgetSettings.PETS,b=AllTimersWidgetSettings.BUILDERS;
  String[][] orders={{l,p,b},{l,b,p},{p,l,b},{p,b,l},{b,l,p},{b,p,l}};
  for(String[] order:orders){
   assertEquals(6,AllTimersWidgetSettings.pairedBuilderBaseCategory(order,0));
   java.util.HashSet<Integer> mapped=new java.util.HashSet<>();
   mapped.add(6);
   for(int slot=1;slot<=3;slot++){
    int expected=order[slot-1].equals(b)?4:order[slot-1].equals(l)?5:7;
    int actual=AllTimersWidgetSettings.pairedBuilderBaseCategory(order,slot);
    assertEquals(expected,actual);
    assertTrue(mapped.add(actual));
   }
   assertEquals(4,mapped.size());
  }
 }

 @Test public void gemCollectionSkipsPickerForSingleOrExplicitAccount(){
  assertNull(GemMineDialog.automaticAccount(java.util.Collections.emptyList(),null));
  assertEquals("A",GemMineDialog.automaticAccount(Arrays.asList("A"),null));
  assertNull(GemMineDialog.automaticAccount(Arrays.asList("A","B"),null));
  assertEquals("B",GemMineDialog.automaticAccount(Arrays.asList("A","B"),"B"));
  assertNull(GemMineDialog.automaticAccount(Arrays.asList("A"),"Deleted"));
 }
 @Test public void builderBaseMaxCategoriesAreIndependentAndSupported(){
  assertTrue(AppData.supportsMaxCategory(CategoryNotificationSettings.BB_BUILDERS));
  assertTrue(AppData.supportsMaxCategory(CategoryNotificationSettings.BB_RESEARCH));
  assertFalse(AppData.supportsMaxCategory(CategoryNotificationSettings.CLOCK_TOWER));
  assertFalse(AppData.supportsMaxCategory(CategoryNotificationSettings.GEM_MINE));
  AllTimersTestData.Account a=new AllTimersTestData.Account("A");
  a.bbBuilderMax=true;
  assertTrue(a.maxFor(4));assertFalse(a.maxFor(0));assertFalse(a.maxFor(5));
  a.bbResearchMax=true;
  assertTrue(a.maxFor(5));assertFalse(a.maxFor(1));
 }
 @Test public void gemWidgetIdleStatusDoesNotDisplayInventory(){
  assertEquals("?",AllTimersTestService.gemIdleLabel(false,false,true));
  assertEquals("Full",AllTimersTestService.gemIdleLabel(true,true,true));
  assertEquals("Vol",AllTimersTestService.gemIdleLabel(true,true,false));
  assertEquals("—",AllTimersTestService.gemIdleLabel(true,false,true));
 }
}
