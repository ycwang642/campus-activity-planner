package com.campusactivity.planner.admin;

import java.util.List;

final class AdminActivityViews {
    private AdminActivityViews() {
    }

    record ActivityList(List<AdminActivity> items) {
    }
}
