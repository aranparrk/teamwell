package com.teamwell.backend.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.data.domain.PageRequest;
import com.teamwell.backend.examsubmission.ExamType;

import com.teamwell.backend.company.Company;
import com.teamwell.backend.company.CompanyRepository;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EmployeeRepositoryTest {

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private CompanyRepository companyRepository;

    @Test
    @DisplayName("UT-BE-CORP-010 기업별 임직원 검색은 이름·사번과 고용 상태로 결과를 거른다")
    void searchesByCompanyKeywordAndEmploymentStatus() {
        Company company = companyRepository.saveAndFlush(new Company("테스트기업", "0000000000"));
        Employee activeEmployee = employeeRepository.saveAndFlush(
                new Employee(company, "E0001", "홍길동"));
        Employee endedEmployee = employeeRepository.saveAndFlush(
                new Employee(company, "E0002", "김길동"));
        ReflectionTestUtils.setField(endedEmployee, "endedAt", LocalDateTime.of(2025, 12, 31, 0, 0));
        employeeRepository.saveAndFlush(endedEmployee);

        assertThat(employeeRepository.searchByCompanyId(company.getId(), "홍", true, null,
                (short) java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear(),
                ExamType.REGULAR, PageRequest.of(0, 10)).getContent())
                .extracting(Employee::getId)
                .containsExactly(activeEmployee.getId());
        assertThat(employeeRepository.searchByCompanyId(company.getId(), "E0002", false, null,
                (short) java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear(),
                ExamType.REGULAR, PageRequest.of(0, 10)).getContent())
                .extracting(Employee::getId)
                .containsExactly(endedEmployee.getId());
        assertThat(employeeRepository.searchByCompanyId(company.getId(), "미등록", null, null,
                (short) java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).getYear(),
                ExamType.REGULAR, PageRequest.of(0, 10)).getContent()).isEmpty();
    }
}
