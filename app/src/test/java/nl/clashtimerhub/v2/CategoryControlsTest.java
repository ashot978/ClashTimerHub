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
  assertEquals(45+20+40+1,AllTimersWidgetSettings.accountRowDp(both,1));
  assertEquals(65+20+40+1,AllTimersWidgetSettings.accountRowDp(both,0));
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

 @Test public void explicitBuilderSortingDoesNotUseOtherVillageOrResearch(){
  AllTimersTestData.Account a=new AllTimersTestData.Account("A"),b=new AllTimersTestData.Account("B");
  a.builderAt=200;a.bbBuilderAt=110;a.labAt=101;
  b.builderAt=150;b.bbBuilderAt=300;
  boolean[] all={true,true,true,true,true,true,true,true};
  assertTrue(AllTimersWidgetSettings.compareTimerPriority(a,b,AllTimersWidgetSettings.sortingCategories(AllTimersWidgetSettings.HOME_NEXT_BUILDER,all))>0);
  assertTrue(AllTimersWidgetSettings.compareTimerPriority(a,b,AllTimersWidgetSettings.sortingCategories(AllTimersWidgetSettings.BB_NEXT_BUILDER,all))<0);
  assertTrue(AllTimersWidgetSettings.compareTimerPriority(a,b,AllTimersWidgetSettings.sortingCategories(AllTimersWidgetSettings.BOTH_NEXT_BUILDER,all))<0);
  a.labReady=4;b.ready=1;
  assertTrue(AllTimersWidgetSettings.compareTimerPriority(a,b,AllTimersWidgetSettings.sortingCategories(AllTimersWidgetSettings.HOME_NEXT_BUILDER,all))>0);
  assertTrue(AllTimersWidgetSettings.compareTimerPriority(a,b,AllTimersWidgetSettings.sortingCategories(AllTimersWidgetSettings.NEXT_VISIBLE_TIMER,all))<0);
 }
 @Test public void legacySortModesAndDropdownMappingRemainStable(){
  boolean[] home={true,true,true,true,false,false,false,false},both={true,true,true,true,true,true,true,true};
  assertEquals(AllTimersWidgetSettings.HOME_NEXT_BUILDER,AllTimersWidgetSettings.resolveSortMode(0,home));
  assertEquals(AllTimersWidgetSettings.NEXT_VISIBLE_TIMER,AllTimersWidgetSettings.resolveSortMode(0,both));
  assertEquals(AllTimersWidgetSettings.NAME,AllTimersWidgetSettings.resolveSortMode(1,both));
  assertEquals(AllTimersWidgetSettings.MANUAL,AllTimersWidgetSettings.resolveSortMode(2,both));
  for(int i=0;i<6;i++)assertEquals(i,AllTimersWidgetSettings.sortOptionIndex(AllTimersWidgetSettings.sortOptionAt(i)));
 }
 @Test public void pairedFloatingButtonsKeepSwordLeftAtEveryScreenEdge(){
  for(int width:new int[]{320,400,720,1200}){
   for(int request:new int[]{-100,0,100,width/2,width-52,width,width+100}){
    int sync=FloatingButtonPositions.pairSyncX(request,width,52,52,6);
    int gem=FloatingButtonPositions.pairGemX(sync,52,6);
    assertTrue(sync>=0);
    assertEquals(58,gem-sync);
    assertTrue(gem+52<=width);
   }
  }
  assertEquals(210,FloatingButtonPositions.pairSyncX(319,320,52,52,6));
  assertEquals(268,FloatingButtonPositions.pairGemX(210,52,6));
 }

 @Test public void builderCountsUseTheSameFormatInBothVillages(){
  AllTimersTestData.Account a=new AllTimersTestData.Account("Shotty");
  a.ready=1;a.builders=5;a.bbBuilderReady=1;a.bbBuilders=1;
  assertEquals("1✓ 5⚒",AllTimersTestService.builderCountLabel(a.ready,a.builders));
  assertEquals("1✓ 1⚒",AllTimersTestService.builderCountLabel(a.bbBuilderReady,a.bbBuilders));
  assertEquals("2✓ 0⚒",AllTimersTestService.builderCountLabel(2,0));
  assertEquals("0✓ 0⚒",AllTimersTestService.builderCountLabel(0,0));
 }
 @Test public void builderBaseMixedCompletionDoesNotMoveTheBuilderTimer(){
  assertFalse(AllTimersTestService.showBuilderBaseReadyBadge(4,1,200,100));
  assertTrue(AllTimersTestService.showBuilderBaseReadyBadge(5,1,200,100));
  assertFalse(AllTimersTestService.showBuilderBaseReadyBadge(5,1,100,100));
  assertFalse(AllTimersTestService.showBuilderBaseReadyBadge(5,0,200,100));
  assertFalse(AllTimersTestService.showBuilderBaseReadyBadge(6,1,200,100));
  assertFalse(AllTimersTestService.showBuilderBaseReadyBadge(7,1,200,100));
 }
 @Test public void builderCountHeaderDoesNotIncreaseWideRowHeightOrShowForHiddenBuilders(){
  boolean[] both={true,true,true,true,true,true,true,true};
  assertEquals(41,AllTimersWidgetSettings.accountRowDp(both,2));
  both[4]=false;
  assertEquals(45+40+1,AllTimersWidgetSettings.accountRowDp(both,1));
  assertEquals(65+40+1,AllTimersWidgetSettings.accountRowDp(both,0));
  boolean[] onlyBb={false,false,false,false,true,true,true,true};
  assertEquals(41,AllTimersWidgetSettings.accountRowDp(onlyBb,2));
  assertEquals(61,AllTimersWidgetSettings.accountRowDp(onlyBb,1));
 }
}
