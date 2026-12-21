package com.carddemo.menu;

public record MenuOption(
        int number,
        String name,
        String programName,
        String userType,
        boolean installed) {
}
