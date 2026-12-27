import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Multi-client TCP file server.
 * Files received from and sent to clients are stored in the server_files folder.
 */
public class Server {
    private static final int PORT = 9000;
    private static final Path STORAGE_DIR = Paths.get("server_files").toAbsolutePath().normalize();
    private static final AtomicInteger CLIENT_COUNT = new AtomicInteger(0);

    public static void main(String[] args) {
        try {
            Files.createDirectories(STORAGE_DIR);
            try (ServerSocket serverSocket = new ServerSocket(PORT)) {
                System.out.println("-------------------------------------");
                System.out.println("       FTP-style Server Started      ");
                System.out.println("Listening on port: " + PORT);
                System.out.println("Storage directory: " + STORAGE_DIR);
                System.out.println("-------------------------------------");

                while (true) {
                    Socket clientSocket = serverSocket.accept();
                    int clientNumber = CLIENT_COUNT.incrementAndGet();
                    System.out.println("Client connected. Active clients: " + clientNumber);
                    Thread clientThread = new Thread(
                            () -> handleClient(clientSocket),
                            "ftp-client-" + clientNumber
                    );
                    clientThread.start();
                }
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }

    private static void handleClient(Socket socket) {
        try (Socket client = socket;
             DataInputStream in = new DataInputStream(new BufferedInputStream(client.getInputStream()));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(client.getOutputStream()))) {

            out.writeUTF("Connected to FTP-style Java Server");
            out.flush();

            while (true) {
                final String command;
                try {
                    command = in.readUTF();
                } catch (EOFException e) {
                    break; // Client closed the connection unexpectedly.
                }

                String[] parts = command.trim().split("\\s+", 3);
                if (parts.length == 0 || parts[0].isEmpty()) {
                    out.writeUTF("Invalid command");
                    out.flush();
                    continue;
                }

                String operation = parts[0].toUpperCase();
                switch (operation) {
                    case "QUIT":
                        if (parts.length != 1) {
                            out.writeUTF("Usage: QUIT");
                        } else {
                            out.writeUTF("Disconnected from server");
                            out.flush();
                            return;
                        }
                        break;
                    case "GET":
                        sendFile(parts, in, out);
                        break;
                    case "PUT":
                        receiveFile(parts, in, out);
                        break;
                    case "INFO":
                        sendInfo(parts, out);
                        break;
                    case "SIZE":
                        sendSize(parts, out);
                        break;
                    case "EXISTS":
                        checkExists(parts, out);
                        break;
                    case "RENAME":
                        renameFile(parts, out);
                        break;
                    case "DELETE":
                        deleteFile(parts, out);
                        break;
                    case "LIST":
                        listFiles(parts, out);
                        break;
                    default:
                        out.writeUTF("Invalid operation");
                }
                out.flush();
            }
        } catch (IOException e) {
            System.err.println("Client connection error: " + e.getMessage());
        } finally {
            int active = CLIENT_COUNT.decrementAndGet();
            System.out.println("Client disconnected. Active clients: " + Math.max(active, 0));
        }
    }

    private static void sendFile(String[] parts, DataInputStream in, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: GET <FileName>");
            return;
        }
        Path path = resolveFile(parts[1]);
        File file = path.toFile();
        if (!file.isFile()) {
            out.writeUTF("FILE_NOT_FOUND");
            return;
        }

        out.writeUTF("FILE_FOUND");
        out.writeLong(file.length());
        try (FileInputStream fileIn = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = fileIn.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
        out.flush();
        System.out.println("Sent file: " + file.getName());
    }

    private static void receiveFile(String[] parts, DataInputStream in, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: PUT <FileName>");
            return;
        }
        Path path = resolveFile(parts[1]);
        out.writeUTF("READY");
        out.flush();

        long fileSize = in.readLong();
        if (fileSize < 0) {
            out.writeUTF("Upload failed: invalid file size");
            return;
        }

        long received = 0;
        try (FileOutputStream fileOut = new FileOutputStream(path.toFile())) {
            byte[] buffer = new byte[8192];
            while (received < fileSize) {
                int requested = (int) Math.min(buffer.length, fileSize - received);
                int count = in.read(buffer, 0, requested);
                if (count == -1) {
                    throw new EOFException("Connection ended before upload completed");
                }
                fileOut.write(buffer, 0, count);
                received += count;
            }
        } catch (IOException e) {
            Files.deleteIfExists(path);
            throw e;
        }

        out.writeUTF("File uploaded successfully");
        System.out.println("Received file: " + path.getFileName());
    }

    private static void sendInfo(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: INFO <FileName>");
            return;
        }
        File file = resolveFile(parts[1]).toFile();
        if (!file.exists()) {
            out.writeUTF("File does not exist");
            return;
        }
        String info = "File name: " + file.getName() + "\n"
                + "File size: " + file.length() + " bytes\n"
                + "Readable: " + file.canRead() + "\n"
                + "Writable: " + file.canWrite();
        out.writeUTF(info);
    }

    private static void sendSize(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: SIZE <FileName>");
            return;
        }
        File file = resolveFile(parts[1]).toFile();
        out.writeUTF(file.isFile() ? "File size is: " + file.length() + " bytes" : "File does not exist");
    }

    private static void checkExists(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: EXISTS <FileName>");
            return;
        }
        out.writeUTF(Files.exists(resolveFile(parts[1])) ? "File exists" : "File does not exist");
    }

    private static void renameFile(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 3) {
            out.writeUTF("Usage: RENAME <OldFileName> <NewFileName>");
            return;
        }
        Path oldPath = resolveFile(parts[1]);
        Path newPath = resolveFile(parts[2]);
        if (!Files.exists(oldPath)) {
            out.writeUTF("Source file does not exist");
        } else if (Files.exists(newPath)) {
            out.writeUTF("A file with the new name already exists");
        } else {
            try {
                Files.move(oldPath, newPath);
                out.writeUTF("File renamed successfully");
            } catch (IOException e) {
                out.writeUTF("Unable to rename file: " + e.getMessage());
            }
        }
    }

    private static void deleteFile(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 2) {
            out.writeUTF("Usage: DELETE <FileName>");
            return;
        }
        Path path = resolveFile(parts[1]);
        if (!Files.exists(path)) {
            out.writeUTF("There is no such file");
        } else if (Files.deleteIfExists(path)) {
            out.writeUTF("File deleted successfully");
        } else {
            out.writeUTF("Unable to delete the file");
        }
    }

    private static void listFiles(String[] parts, DataOutputStream out) throws IOException {
        if (parts.length != 1) {
            out.writeUTF("Usage: LIST");
            return;
        }
        File[] files = STORAGE_DIR.toFile().listFiles(File::isFile);
        if (files == null || files.length == 0) {
            out.writeUTF("No files available");
            return;
        }
        StringBuilder result = new StringBuilder();
        for (File file : files) {
            result.append(file.getName()).append('\n');
        }
        out.writeUTF(result.toString());
    }

    /** Accepts file names only, preventing clients from accessing paths outside STORAGE_DIR. */
    private static Path resolveFile(String fileName) throws IOException {
        if (fileName == null || fileName.isBlank()) {
            throw new IOException("File name cannot be empty");
        }
        Path path = STORAGE_DIR.resolve(fileName).normalize();
        if (!path.getParent().equals(STORAGE_DIR) || fileName.equals(".") || fileName.equals("..")) {
            throw new IOException("Only file names inside the server storage directory are allowed");
        }
        return path;
    }
}
