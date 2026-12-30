package com.teamwell.backend.employee;

import java.util.List;

public record EmployeeExcelRegistrationResponse(int registeredCount, int errorCount,
        List<EmployeeExcelRowError> errorRows) {
}
