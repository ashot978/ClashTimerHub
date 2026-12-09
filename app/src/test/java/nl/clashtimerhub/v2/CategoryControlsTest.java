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
}
