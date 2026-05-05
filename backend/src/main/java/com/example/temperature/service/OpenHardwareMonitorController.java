package com.example.temperature.service;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

public class OpenHardwareMonitorController {
    private static final List<String> OHM_EXECUTABLES = Arrays.asList(
            "OpenHardwareMonitor.exe",
            "LibreHardwareMonitor.exe"
    );
    private static final List<String> OHM_CONFIGS = Arrays.asList(
            "OpenHardwareMonitor.config",
            "OpenHardwareMonitor.exe.config",
            "LibreHardwareMonitor.config",
            "LibreHardwareMonitor.exe.config"
    );
    private static final String RUN_WEB_SERVER_KEY = "runWebServerMenuItem";
    private static final String LISTENER_PORT_KEY = "listenerPort";
    private static final String OHM_HOST = "127.0.0.1";

    public String enableRemoteWebServer(int port) throws IOException, InterruptedException {
        Path executable = findExecutablePath();
        if (executable == null) {
            return "OpenHardwareMonitor executable not found. Please place OpenHardwareMonitor.exe in the project or set OPENHARDWAREMONITOR_PATH.";
        }

        Path configFile = resolveConfigFile(executable);
        if (configFile == null) {
            return "OpenHardwareMonitor config file not found and could not be created. Please ensure the OHM executable path is correct.";
        }

        updateConfig(configFile, port);
        startOpenHardwareMonitor(executable);

        if (waitForServer(port)) {
            return "Remote Web Server enabled and accessible at http://" + OHM_HOST + ":" + port + "/data.json";
        }

        throw new IllegalStateException("OHM started but remote web server did not become available at http://" + OHM_HOST + ":" + port + "/data.json");
    }

    public void ensureRemoteWebServerEnabled(int port) throws IOException {
        Path executable = findExecutablePath();
        if (executable == null) {
            return;
        }
        Path configFile = resolveConfigFile(executable);
        if (configFile != null) {
            updateConfig(configFile, port);
        }
    }

    private Path findExecutablePath() {
        String envPath = System.getenv("OPENHARDWAREMONITOR_PATH");
        if (envPath != null && !envPath.isBlank()) {
            Path envFile = Paths.get(envPath);
            if (Files.isRegularFile(envFile)) {
                return envFile;
            }
        }

        Path nestedDir = Paths.get("OpenHardwareMonitor");
        if (Files.isDirectory(nestedDir) && isCompleteOhmFolder(nestedDir)) {
            for (String name : OHM_EXECUTABLES) {
                Path nested = nestedDir.resolve(name);
                if (Files.isRegularFile(nested)) {
                    return nested.toAbsolutePath();
                }
            }
        }

        for (String name : OHM_EXECUTABLES) {
            Path local = Paths.get(name);
            if (Files.isRegularFile(local) && isCompleteOhmFolder(local.getParent())) {
                return local.toAbsolutePath();
            }
        }

        if (Files.isDirectory(nestedDir)) {
            for (String name : OHM_EXECUTABLES) {
                Path nested = nestedDir.resolve(name);
                if (Files.isRegularFile(nested)) {
                    return nested.toAbsolutePath();
                }
            }
        }

        return null;
    }

    private boolean isCompleteOhmFolder(Path dir) {
        return Files.isRegularFile(dir.resolve("OpenHardwareMonitor.exe")) &&
                Files.isRegularFile(dir.resolve("Aga.Controls.dll")) &&
                Files.isRegularFile(dir.resolve("OpenHardwareMonitorLib.dll"));
    }

    private Path resolveConfigFile(Path executable) throws IOException {
        Path executableDir = executable.getParent();
        for (String configName : OHM_CONFIGS) {
            Path candidate = executableDir.resolve(configName);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }

        Path globalConfig = findExistingConfigGlobal();
        if (globalConfig != null) {
            Path target = executableDir.resolve(globalConfig.getFileName());
            if (!Files.isRegularFile(target)) {
                Files.copy(globalConfig, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        }

        String configName = executable.getFileName().toString().toLowerCase().contains("libre") ? "LibreHardwareMonitor.config" : "OpenHardwareMonitor.config";
        Path newConfig = executableDir.resolve(configName);
        createDefaultConfig(newConfig);
        return newConfig;
    }

    private Path findExistingConfigGlobal() {
        String envPath = System.getenv("OPENHARDWAREMONITOR_PATH");
        if (envPath != null && !envPath.isBlank()) {
            Path envFile = Paths.get(envPath).toAbsolutePath();
            Path envDir = envFile.getParent();
            if (envDir != null) {
                for (String configName : OHM_CONFIGS) {
                    Path candidate = envDir.resolve(configName);
                    if (Files.isRegularFile(candidate)) {
                        return candidate;
                    }
                }
            }
        }

        for (String configName : OHM_CONFIGS) {
            Path local = Paths.get(configName);
            if (Files.isRegularFile(local)) {
                return local.toAbsolutePath();
            }
            Path nested = Paths.get("OpenHardwareMonitor", configName);
            if (Files.isRegularFile(nested)) {
                return nested.toAbsolutePath();
            }
        }
        return null;
    }

    private void createDefaultConfig(Path configFile) throws IOException {
        String content = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<configuration>\n  <appSettings>\n  </appSettings>\n</configuration>\n";
        Files.writeString(configFile, content, StandardCharsets.UTF_8);
    }

    private void updateConfig(Path configFile, int port) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setIgnoringComments(true);
            factory.setIgnoringElementContentWhitespace(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document document = builder.parse(configFile.toFile());
            document.getDocumentElement().normalize();

            Element appSettings = (Element) document.getElementsByTagName("appSettings").item(0);
            if (appSettings == null) {
                appSettings = document.createElement("appSettings");
                document.getDocumentElement().appendChild(appSettings);
            }

            boolean runKeyFound = false;
            boolean portKeyFound = false;
            NodeList nodes = appSettings.getElementsByTagName("add");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element add = (Element) nodes.item(i);
                String key = add.getAttribute("key");
                if (RUN_WEB_SERVER_KEY.equals(key)) {
                    add.setAttribute("value", "true");
                    runKeyFound = true;
                }
                if (LISTENER_PORT_KEY.equals(key)) {
                    add.setAttribute("value", Integer.toString(port));
                    portKeyFound = true;
                }
            }

            if (!runKeyFound) {
                Element add = document.createElement("add");
                add.setAttribute("key", RUN_WEB_SERVER_KEY);
                add.setAttribute("value", "true");
                appSettings.appendChild(add);
            }
            if (!portKeyFound) {
                Element add = document.createElement("add");
                add.setAttribute("key", LISTENER_PORT_KEY);
                add.setAttribute("value", Integer.toString(port));
                appSettings.appendChild(add);
            }

            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            transformer.transform(new DOMSource(document), new StreamResult(Files.newOutputStream(configFile)));
        } catch (Exception e) {
            throw new IOException("Failed to update OHM config file: " + configFile, e);
        }
    }

    private void startOpenHardwareMonitor(Path executable) throws IOException {
        try {
            ProcessBuilder builder = new ProcessBuilder(executable.toString());
            builder.directory(executable.getParent().toFile());
            builder.start();
        } catch (IOException firstException) {
            if (isWindows() && firstException.getMessage() != null && firstException.getMessage().contains("error=740")) {
                String executablePath = executable.toAbsolutePath().toString();
                String workingDir = executable.getParent().toAbsolutePath().toString();
                String command = "Start-Process -FilePath '" + executablePath.replace("'", "''") + "' -WorkingDirectory '" + workingDir.replace("'", "''") + "' -Verb RunAs";
                ProcessBuilder builder = new ProcessBuilder("powershell", "-NoProfile", "-Command", command);
                builder.directory(executable.getParent().toFile());
                builder.start();
            } else {
                throw firstException;
            }
        }
    }

    private boolean isWindows() {
        String osName = System.getProperty("os.name");
        return osName != null && osName.toLowerCase().contains("win");
    }

    private boolean waitForServer(int port) {
        String url = "http://" + OHM_HOST + ":" + port + "/data.json";
        for (int i = 0; i < 8; i++) {
            if (isServerAvailable(url)) {
                return true;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return false;
    }

    private boolean isServerAvailable(String urlString) {
        try {
            java.net.URL url = new java.net.URL(urlString);
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(1000);
            connection.setReadTimeout(1000);
            connection.setRequestMethod("GET");
            int code = connection.getResponseCode();
            connection.disconnect();
            return code == 200;
        } catch (IOException e) {
            return false;
        }
    }
}
