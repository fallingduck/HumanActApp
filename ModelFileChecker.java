import java.io.*;
import java.util.zip.*;

public class ModelFileChecker {
    public static void main(String[] args) {
        if (args.length != 1) {
            System.out.println("Usage: java ModelFileChecker <model_file>");
            return;
        }
        
        String modelFile = args[0];
        System.out.println("Checking model file: " + modelFile);
        
        try {
            File file = new File(modelFile);
            System.out.println("File size: " + file.length() + " bytes");
            
            // Check file header
            FileInputStream fis = new FileInputStream(file);
            byte[] header = new byte[16];
            fis.read(header);
            fis.close();
            
            System.out.print("File header: ");
            for (byte b : header) {
                System.out.printf("%02X ", b);
            }
            System.out.println();
            
            // Check if it's a ZIP file
            if (header[0] == 0x50 && header[1] == 0x4B) {
                System.out.println("This appears to be a ZIP file (PK header found)");
                checkZipContents(file);
            } else {
                System.out.println("This is NOT a ZIP file");
                
                // Check for PyTorch pickle format
                if (header[0] == 0x80 && header[6] == 'p' && header[7] == 'k') {
                    System.out.println("This appears to be a Python pickle file");
                }
            }
            
        } catch (Exception e) {
            System.out.println("Error checking file: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    private static void checkZipContents(File file) {
        try {
            ZipInputStream zis = new ZipInputStream(new FileInputStream(file));
            ZipEntry entry;
            System.out.println("\nZIP contents:");
            
            while ((entry = zis.getNextEntry()) != null) {
                System.out.println("  " + entry.getName() + " (" + entry.getSize() + " bytes)");
                zis.closeEntry();
            }
            zis.close();
        } catch (Exception e) {
            System.out.println("Error reading ZIP contents: " + e.getMessage());
        }
    }
}