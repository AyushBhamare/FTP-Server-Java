import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

/** Command-line client for the Java TCP file server. */
public class FTPClient {
    private static final String SERVER_HOST = "127.0.0.1";
    private static final int SERVER_PORT = 9000;
    private static final Path DOWNLOAD_DIR = Paths.get("downloads").toAbsolutePath().normalize();

    public static void main(String[] args) {
        try {
            Files.createDirectories(DOWNLOAD_DIR);
            try (Scanner scanner = new Scanner(System.in);
                 Socket socket = new Socket(SERVER_HOST, SERVER_PORT);
                 DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

                System.out.println("-------------------------------------");
                System.out.println("       FTP-style Client Started     ");
                System.out.println("-------------------------------------");
                System.out.println(in.readUTF());

                boolean connected = true;
                while (connected) {
                    printHelp();
                    System.out.print("Enter command: ");
                    String command = scanner.nextLine().trim();
                    if (command.isEmpty()) {
                        continue;
                    }

                    String[] parts = command.split("\\s+", 3);
                    String operation = parts[0].toUpperCase();
                    switch (operation) {
                        case "GET":
                            downloadFile(parts, out, in);
                            break;
                        case "PUT":
                            uploadFile(parts, out, in);
                            break;
                        case "INFO":
                        case "SIZE":
                        case "EXISTS":
                        case "DELETE":
                            if (parts.length != 2) {
                                System.out.println("Usage: " + operation + " <FileName>");
                            } else {
                                out.writeUTF(command);
                                out.flush();
                                System.out.println(in.readUTF());
                            }
                            break;
                        case "RENAME":
                            if (parts.length != 3) {
                                System.out.println("Usage: RENAME <OldFileName> <NewFileName>");
                            } else {
                                out.writeUTF(command);
                                out.flush();
                                System.out.println(in.readUTF());
                            }
                            break;
                        case "LIST":
                            if (parts.length != 1) {
                                System.out.println("Usage: LIST");
                            } else {
                                out.writeUTF(command);
                                out.flush();
                                System.out.println("Files on server:\n" + in.readUTF());
                            }
                            break;
                        case "QUIT":
                            if (parts.length != 1) {
                                System.out.println("Usage: QUIT");
                            } else {
                                out.writeUTF("QUIT");
                                out.flush();
                                System.out.println(in.readUTF());
                                connected = false;
                            }
                            break;
                        default:
                            System.out.println("Unknown command. Please choose a command from the list.");
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Client error: " + e.getMessage());
            System.err.println("Make sure the server is running on " + SERVER_HOST + ":" + SERVER_PORT + ".");
        }
    }

    private static void printHelp() {
        System.out.println("\nFTP commands: LIST | EXISTS <FileName> | INFO <FileName> | SIZE <FileName>");
        System.out.println("              GET <FileName> | PUT <FileName> | DELETE <FileName>");
        System.out.println("              RENAME <OldFileName> <NewFileName> | QUIT");
    }

    private static void downloadFile(String[] parts, DataOutputStream out, DataInputStream in) throws IOException {
        if (parts.length != 2) {
            System.out.println("Usage: GET <FileName>");
            return;
        }
        String fileName = parts[1];
        Path destination = resolveDownload(fileName);
        out.writeUTF("GET " + fileName);
        out.flush();

        String response = in.readUTF();
        if (response.equals("FILE_NOT_FOUND")) {
            System.out.println("File not found on server");
            return;
        }
        if (!response.equals("FILE_FOUND")) {
            System.out.println(response);
            return;
        }

        long fileSize = in.readLong();
        long received = 0;
        try (FileOutputStream fileOut = new FileOutputStream(destination.toFile())) {
            byte[] buffer = new byte[8192];
            while (received < fileSize) {
                int requested = (int) Math.min(buffer.length, fileSize - received);
                int count = in.read(buffer, 0, requested);
                if (count == -1) {
                    throw new EOFException("Connection ended before download completed");
                }
                fileOut.write(buffer, 0, count);
                received += count;
            }
        } catch (IOException e) {
            Files.deleteIfExists(destination);
            throw e;
        }
        System.out.println("Downloaded successfully: " + destination);
    }

    private static void uploadFile(String[] parts, DataOutputStream out, DataInputStream in) throws IOException {
        if (parts.length != 2) {
            System.out.println("Usage: PUT <FileName>");
            return;
        }
        File file = new File(parts[1]);
        if (!file.isFile() || !file.canRead()) {
            System.out.println("Local file does not exist or cannot be read");
            return;
        }

        out.writeUTF("PUT " + file.getName());
        out.flush();
        String response = in.readUTF();
        if (!response.equals("READY")) {
            System.out.println(response);
            return;
        }

        out.writeLong(file.length());
        try (FileInputStream fileIn = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = fileIn.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
        out.flush();
        System.out.println(in.readUTF());
    }

    private static Path resolveDownload(String fileName) throws IOException {
        Path path = DOWNLOAD_DIR.resolve(fileName).normalize();
        if (!path.getParent().equals(DOWNLOAD_DIR) || fileName.equals(".") || fileName.equals("..")) {
            throw new IOException("Please provide a file name, not a directory path");
        }
        return path;
    }
}
