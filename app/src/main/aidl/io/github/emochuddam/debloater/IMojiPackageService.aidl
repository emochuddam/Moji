package io.github.emochuddam.debloater;

interface IMojiPackageService {
    int uid() = 1;
    String execute(String command) = 2;
    void destroy() = 16777114;
}
