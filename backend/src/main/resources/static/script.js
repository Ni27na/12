const tempElement = document.getElementById('cpuTempValue');
const statusElement = document.getElementById('statusText');
const warningThreshold = 90;
let alerted = false;

async function fetchCpuTemp() {
    try {
        const response = await fetch('/api/current-temp');
        if (!response.ok) {
            throw new Error(`HTTP ${response.status}`);
        }

        const data = await response.json();
        const temp = Number(data.cpu_temp);

        if (Number.isFinite(temp)) {
            tempElement.textContent = `${temp.toFixed(1)}℃`;
            tempElement.classList.toggle('high', temp > warningThreshold);
            statusElement.textContent = temp > warningThreshold ? '警告：温度过高' : '温度正常';

            if (temp > warningThreshold && !alerted) {
                alerted = true;
                alert('温度过高');
            }
            if (temp <= warningThreshold) {
                alerted = false;
            }
        } else {
            tempElement.textContent = '--℃';
            statusElement.textContent = '无法读取温度，请检查后端服务';
        }
    } catch (error) {
        tempElement.textContent = '--℃';
        statusElement.textContent = '请求失败：' + error.message;
    }
}

async function enableOhmServer() {
    const enableButton = document.getElementById('enableOhmButton');
    const enableStatusElement = document.getElementById('enableStatusText');
    enableButton.disabled = true;
    enableStatusElement.textContent = '正在尝试启动 OpenHardwareMonitor 远程 Web Server...';

    try {
        const response = await fetch('/api/enable-ohm', { method: 'POST' });
        const data = await response.json();

        if (response.ok && data.status === 'ok') {
            enableStatusElement.textContent = '已启用：' + data.message;
            fetchCpuTemp();
        } else {
            enableStatusElement.textContent = '启用失败：' + (data.message || response.statusText);
        }
    } catch (error) {
        enableStatusElement.textContent = '请求失败：' + error.message;
    } finally {
        enableButton.disabled = false;
    }
}

document.addEventListener('DOMContentLoaded', () => {
    const enableButton = document.getElementById('enableOhmButton');
    enableButton.addEventListener('click', enableOhmServer);

    fetchCpuTemp();
    setInterval(fetchCpuTemp, 2000);
});
