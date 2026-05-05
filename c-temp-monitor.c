#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <ctype.h>

static int parse_linux_temperature(const char *line, double *out) {
    const char *p = strchr(line, '+');
    if (p == NULL) {
        p = strchr(line, '-');
    }
    if (p == NULL) {
        return 0;
    }

    char *end;
    double value = strtod(p, &end);
    if (end == p) {
        return 0;
    }

    if (strchr(end, 'C') || strchr(end, 'c')) {
        *out = value;
        return 1;
    }
    return 0;
}

static int parse_double_line(const char *line, double *out) {
    char *end;
    double value = strtod(line, &end);
    if (end == line) {
        return 0;
    }
    *out = value;
    return 1;
}

int main(void) {
#ifdef _WIN32
    const char *command = "powershell -NoProfile -Command \"& { $uri = 'http://127.0.0.1:8085/data.json'; try { $json = Invoke-RestMethod -Uri $uri -TimeoutSec 5 -ErrorAction Stop; function Walk($node) { if ($node -and $node.PSObject.Properties.Name -contains 'Text' -and $node.Text -eq 'CPU Package' -and $node.PSObject.Properties.Name -contains 'Value' -and $node.Value -match '([0-9]+(\\.[0-9]+)?)') { [Console]::Write($matches[1]); exit 0 }; if ($node -and $node.PSObject.Properties.Name -contains 'Children') { foreach ($child in $node.Children) { Walk $child } } }; Walk $json; } catch {}; exit 1 }\"";
#else
    const char *command = "sensors 2>/dev/null";
#endif
    FILE *pipe = popen(command, "r");
    if (!pipe) {
        printf("{\"cpu_temp\": null}\n");
        return 0;
    }

    char line[512];
    double temperature = 0.0;
    int found = 0;

    while (fgets(line, sizeof(line), pipe)) {
#ifdef _WIN32
        if (parse_double_line(line, &temperature)) {
            found = 1;
            break;
        }
#else
        if (parse_linux_temperature(line, &temperature)) {
            found = 1;
            break;
        }
#endif
    }

    pclose(pipe);

    if (found) {
        printf("{\"cpu_temp\": %.1f}\n", temperature);
    } else {
        printf("{\"cpu_temp\": null}\n");
    }

    return 0;
}
