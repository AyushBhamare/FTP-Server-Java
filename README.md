# FTP-Style File Transfer Server (Java)

A multithreaded client-server file transfer application built with Java TCP sockets. The server accepts multiple client connections and handles each connected client on a separate thread.

> **Note:** This is a custom FTP-style protocol over TCP sockets. It is not a complete standards-compliant FTP implementation: it does not implement FTP control/data channels, active/passive mode, or user authentication.

## Features

- Multiple simultaneous clients using Java threads
- TCP socket-based client-server communication
- Upload files with `PUT`
- Download files with `GET`
- List server files with `LIST`
- Check file existence with `EXISTS`
- View file details with `INFO`
- Check file size with `SIZE`
- Rename files with `RENAME`
- Delete files with `DELETE`
- Buffered byte-stream transfer and file-size-based transfer completion
- Per-client connection handling and resource cleanup
- Server-side storage directory and basic filename/path validation

## Requirements

- JDK 11 or later
- Terminal / Command Prompt

## Project structure

```text
FTP-Server-Java/
├── Server.java
├── FTPClient.java
├── README.md
└── .gitignore
```

The server creates a `server_files/` directory for uploaded files. The client creates a `downloads/` directory for downloaded files.

## Run the project

Open a terminal in this project directory.

### 1. Compile

```bash
javac Server.java FTPClient.java
```

### 2. Start the server

In terminal 1:

```bash
java Server
```

The server listens on port `9000`.

### 3. Start a client

Open terminal 2 in the same project directory:

```bash
java FTPClient
```

To test multiple simultaneous clients, open additional terminals and run `java FTPClient` in each one.

## Available commands

| Command | Description |
|---|---|
| `LIST` | List files stored on the server |
| `PUT <FileName>` | Upload a local file to the server |
| `GET <FileName>` | Download a server file into the client's `downloads/` folder |
| `EXISTS <FileName>` | Check whether a server file exists |
| `INFO <FileName>` | Display file details |
| `SIZE <FileName>` | Display file size |
| `RENAME <OldName> <NewName>` | Rename a server file |
| `DELETE <FileName>` | Delete a server file |
| `QUIT` | Disconnect from the server |

## Important notes

- The client connects to `127.0.0.1:9000` by default. For clients on another computer, change `SERVER_HOST` in `FTPClient.java` to the server computer's reachable IP address and ensure port `9000` is allowed through the firewall.
- This project currently has no user authentication or encryption. Do not expose it to an untrusted network or use it to transfer sensitive files.
- File names are handled as single command arguments; filenames containing spaces are not supported.
