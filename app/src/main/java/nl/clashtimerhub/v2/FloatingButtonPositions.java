package nl.clashtimerhub.v2;

/** The Sync sword is the physical left anchor; never flip or stack the pair. */
final class FloatingButtonPositions {
 private FloatingButtonPositions(){}
 static int clamp(int requested,int available,int size){
  return Math.max(0,Math.min(Math.max(0,available-size),requested));
 }
 static int pairSyncX(int requested,int screenWidth,int syncWidth,int gemWidth,int gap){
  return clamp(requested,screenWidth,syncWidth+gemWidth+gap);
 }
 static int pairGemX(int syncX,int syncWidth,int gap){return syncX+syncWidth+gap;}
}
