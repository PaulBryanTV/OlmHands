import net.runelite.cache.definitions.*;
import net.runelite.cache.definitions.loaders.*;
import java.nio.file.*;
import java.util.*;
public class Groups {
  public static void main(String[] a) throws Exception {
    for (int id : new int[]{32526,32516}) {
      ModelDefinition md=new ModelLoader().load(id,Files.readAllBytes(Paths.get("/home/claude/olmdata/models/"+id)));
      int[] g=md.packedVertexGroups; Map<Integer,double[]> acc=new TreeMap<>();
      for(int v=0;v<md.vertexCount;v++){double[] s=acc.computeIfAbsent(g[v],k->new double[4]);s[0]+=md.vertexX[v];s[1]+=md.vertexY[v];s[2]+=md.vertexZ[v];s[3]++;}
      System.out.println("model "+id);
      for(var e: acc.entrySet()){double[] s=e.getValue();System.out.printf("  group %3d n=%4d centre (%6.0f,%6.0f,%6.0f)%n",e.getKey(),(int)s[3],s[0]/s[3],s[1]/s[3],s[2]/s[3]);}
      StringBuilder sb=new StringBuilder(); for(int v=0;v<md.vertexCount;v++){sb.append(g[v]).append(v<md.vertexCount-1?",":"");}
      Files.write(Paths.get("/home/claude/olmdata/groups_"+id+".json"),("["+sb+"]").getBytes());
    }
  }
}
