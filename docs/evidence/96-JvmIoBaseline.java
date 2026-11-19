import java.nio.file.*;
public class JvmIoBaseline {
 public static void main(String[] args) throws Exception {
  Path p=Files.createTempFile("jvm-io-baseline-", ".txt");
  Files.writeString(p,"baseline"); Files.delete(p);
 }
}
