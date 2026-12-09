package nl.clashtimerhub.v2;

import android.content.SharedPreferences;

/** Separate notification preferences; never read widget visibility as notification policy. */
final class CategoryNotificationSettings {
 static final String HOME_BUILDERS="Bouwers",HOME_RESEARCH="Laboratorium",HOME_PETS="Pets",HOME_HELPERS="Helpers";
 static final String BB_BUILDERS="BuilderBaseBuilders",BB_RESEARCH="BuilderBaseResearch",
  CLOCK_TOWER="ClockTower",GEM_MINE="GemMine";
 static final String[] HOME={HOME_BUILDERS,HOME_RESEARCH,HOME_PETS,HOME_HELPERS};
 static final String[] BUILDER_BASE={BB_BUILDERS,BB_RESEARCH,CLOCK_TOWER,GEM_MINE};
 private CategoryNotificationSettings(){}
 static String key(String category){return "notifyCategory_"+category;}
 static boolean defaultEnabled(String category){
  // Preserve all existing upgrade alarms. Newly introduced reminders opt in.
  return HOME_BUILDERS.equals(category)||HOME_RESEARCH.equals(category)||HOME_PETS.equals(category);
 }
 static boolean known(String category){
  for(String c:HOME)if(c.equals(category))return true;
  for(String c:BUILDER_BASE)if(c.equals(category))return true;
  return false;
 }
 static boolean enabled(SharedPreferences prefs,String category){
  // Legacy/custom categories keep their pre-existing behavior.
  return !known(category)||prefs.getBoolean(key(category),defaultEnabled(category));
 }
}
