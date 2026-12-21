package dev.rodrigo.hzmonitor.advanced;

interface IHzControlService {
    void destroy() = 16777114;
    String getSystemSetting(String key) = 1;
    String putSystemSetting(String key, String value) = 2;
    String deleteSystemSetting(String key) = 3;
    String getSamsungRefreshMode() = 4;
    String getDisplaySize() = 5;
}
