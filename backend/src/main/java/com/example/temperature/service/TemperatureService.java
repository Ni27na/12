package com.example.temperature.service;

import com.example.temperature.service.OpenHardwareMonitorController;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TemperatureService {
    private static final OpenHardwareMonitorController OHM_CONTROLLER = new OpenHardwareMonitorController();
    private static final Pattern TEMP_PATTERN = Pattern.compile("\"cpu_temp\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final String[] OHM_EXECUTABLES = {"OpenHardwareMonitor.exe", "LibreHardwareMonitor.exe"};
    private static final int OHM_PORT = getOhmPort();
    private static final String OHM_URL = "http://127.0.0.1:" + OHM_PORT + "/data.json";

    public double getCurrentCpuTemperature() throws IOException, InterruptedException {
        ensureOpenHardwareMonitorRunning();
        String command = determineCommand();
        Process process = Runtime.getRuntime().exec(command);

        try (BufferedReader outputReader = new BufferedReader(new InputStreamReader(process.getInputStream()));
             BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()))) {
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = outputReader.readLine()) != null) {
                output.append(line.trim());
            }

            StringBuilder errorOutput = new StringBuilder();
            while ((line = errorReader.readLine()) != null) {
                errorOutput.append(line).append(System.lineSeparator());
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new IllegalStateException("Temperature reader returned error: " + exitCode + "\n" + errorOutput);
            }

            if (output.isEmpty()) {
                throw new IllegalStateException("Temperature reader produced no output; check the command.");
            }

            Matcher matcher = TEMP_PATTERN.matcher(output.toString());
            if (!matcher.find()) {
                throw new IllegalStateException("Unable to parse temperature result: " + output);
            }
            return Double.parseDouble(matcher.group(1));
        }
    }

    private void ensureOpenHardwareMonitorRunning() {
        if (isOhmServerAvailable()) {
            return;
        }

        try {
            OHM_CONTROLLER.ensureRemoteWebServerEnabled(OHM_PORT);
        } catch (IOException ignored) {
            // Ignore config update failure and continue to attempt launch.
        }

        String executablePath = findOhmExecutable();
        if (executablePath == null) {
            return;
        }

        try {
            new ProcessBuilder(executablePath).start();
            for (int i = 0; i < 8; i++) {
                if (isOhmServerAvailable()) {
                    return;
                }
                Thread.sleep(1000);
            }
        } catch (IOException | InterruptedException ignored) {
            // If launch fails, fallback to the current behavior and let the caller handle it.
        }

        if (isOhmProcessRunning()) {
            throw new IllegalStateException("OpenHardwareMonitor is running but its Remote Web Server is not responding at " + OHM_URL + ". " +
                    "Open OpenHardwareMonitor and enable the Remote Web Server option in the UI.");
        }
    }

    private boolean isOhmProcessRunning() {
        String osName = System.getProperty("os.name").toLowerCase();
        if (!osName.contains("win")) {
            return false;
        }

        try {
            Process process = new ProcessBuilder("tasklist", "/FI", "IMAGENAME eq OpenHardwareMonitor.exe").start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.trim().startsWith("OpenHardwareMonitor.exe")) {
                        return true;
                    }
                }
            }
            process.waitFor();
        } catch (IOException | InterruptedException ignored) {
        }
        return false;
    }

    private boolean isOhmServerAvailable() {
        try {
            URL url = new URL(OHM_URL);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(1500);
            connection.setRequestMethod("GET");
            connection.connect();
            int code = connection.getResponseCode();
            connection.disconnect();
            return code == 200;
        } catch (IOException e) {
            return false;
        }
    }

    private String findOhmExecutable() {
        String envPath = System.getenv("OPENHARDWAREMONITOR_PATH");
        if (envPath != null && !envPath.isBlank()) {
            File envFile = new File(envPath);
            if (envFile.exists() && envFile.isFile()) {
                return envFile.getAbsolutePath();
            }
        }

        for (String name : OHM_EXECUTABLES) {
            File file = new File(name);
            if (file.exists() && file.isFile()) {
                return file.getAbsolutePath();
            }
            File parentFile = new File("..", name);
            if (parentFile.exists() && parentFile.isFile()) {
                return parentFile.getAbsolutePath();
            }
        }
        return null;
    }

    private static int getOhmPort() {
        String env = System.getenv("OPENHARDWAREMONITOR_PORT");
        if (env != null) {
            try {
                return Integer.parseInt(env);
            } catch (NumberFormatException ignored) {
            }
        }
        return 8085;
    }

    private String determineCommand() {
        String envPath = System.getenv("CPU_TEMP_READER_PATH");
        if (envPath != null && !envPath.isBlank()) {
            File envFile = new File(envPath);
            if (envFile.exists() && envFile.isFile()) {
                return envFile.getAbsolutePath();
            }
        }

        String[] candidates = {
                "cpu_temp_reader.exe",
                "backend" + File.separator + "cpu_temp_reader.exe",
                ".." + File.separator + "backend" + File.separator + "cpu_temp_reader.exe",
                "src" + File.separator + "main" + File.separator + "resources" + File.separator + "cpu_temp_reader.exe"
        };

        for (String candidate : candidates) {
            File candidateFile = new File(candidate);
            if (candidateFile.exists() && candidateFile.isFile()) {
                return candidateFile.getAbsolutePath();
            }
        }

        throw new IllegalStateException("Cannot find cpu_temp_reader.exe. Please place it in the backend directory or set CPU_TEMP_READER_PATH.");
    }
}
