package com.iiuc.ums.home.content;

/**
 * A degree program, e.g. B.Sc. in Computer Science and Engineering.
 */
public record Program(String name, String abbreviation, Level level, String faculty) {

    public enum Level {
        UNDERGRADUATE,
        POSTGRADUATE
    }
}
