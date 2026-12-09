package com.iiuc.ums.home.content;

import java.util.List;

/**
 * A faculty and the departments under it.
 *
 * @param icon Bootstrap Icons class name without the "bi-" prefix
 */
public record Faculty(String code, String name, String icon, List<Department> departments) {

    public Faculty {
        departments = List.copyOf(departments);
    }
}
