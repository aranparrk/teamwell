package com.teamwell.backend.employee;

import java.time.LocalDate;
import java.util.List;

public record EmployeeExcelValidationResponse(
        int totalRows,
        int validCount,
        int errorCount,
        List<ValidRow> validRows,
        List<EmployeeExcelRowError> errorRows) {

    public record ValidRow(
            int rowNumber,
            String employeeNo,
            String name,
            String phoneNumber,
            String workEmail,
            LocalDate birthDate,
            Gender gender,
            String department,
            String jobTitle,
            LocalDate joinedOn) {

        public EmployeeProfileRequest toRequest() {
            return new EmployeeProfileRequest(employeeNo, name, phoneNumber, workEmail, birthDate, gender,
                    department, jobTitle, joinedOn);
        }
    }
}
