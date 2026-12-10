package nl.clashtimerhub.v2;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class BuilderBaseSyncStateTest {
 @Test public void levelsAndUpgradeTimerComeFromBuilderBaseNotHomeVillage()throws Exception{
  JSONObject export=new JSONObject("{\"buildings\":[{\"data\":1000058,\"lvl\":1}],\"buildings2\":[{\"data\":1000058,\"lvl\":7,\"cnt\":1},{\"data\":1000039,\"lvl\":9,\"timer\":600}]}");
  JSONObject state=BuilderBaseSyncState.observe(export,1000L);
  assertEquals(7,state.getJSONObject("gemMine").getInt("reportedLevel"));
  assertEquals(9,state.getJSONObject("clockTower").getInt("reportedLevel"));
  assertEquals(600,state.getJSONObject("clockTower").getLong("upgradeRemainingSeconds"));
  assertFalse(state.getBoolean("gemMineCollectionKnown"));
 }
 @Test public void normalExportNeverMeansMineWasCollected()throws Exception{
  JSONObject state=BuilderBaseSyncState.observe(new JSONObject("{\"buildings2\":[{\"data\":1000058,\"lvl\":10,\"cnt\":1}]}"),1000L);
  assertFalse(state.getBoolean("gemMineCollectionKnown"));
  assertFalse(state.has("collectedAt"));
 }
 @Test public void missingBuilderBaseIsUnknownNotLevelZero()throws Exception{
  assertNull(BuilderBaseSyncState.observe(new JSONObject("{}"),1000L));
 }
 @Test public void duplicateUniqueBuildingIsAmbiguous()throws Exception{
  JSONObject state=BuilderBaseSyncState.observe(new JSONObject("{\"buildings2\":[{\"data\":1000058,\"lvl\":7},{\"data\":1000058,\"lvl\":8}]}"),1000L);
  assertFalse(state.has("gemMine"));
  assertTrue(state.getBoolean("gemMineAmbiguous"));
 }
}
