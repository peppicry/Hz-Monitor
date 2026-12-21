package dev.rodrigo.hzmonitor.screen;

interface IScreenConfigurationService {
    void destroy() = 16777114;
    String state(boolean refresh) = 1;
    String prepare(String request) = 2;
    String apply(String token) = 3;
    String confirm(String token) = 4;
    String cancel(String token) = 5;
}
