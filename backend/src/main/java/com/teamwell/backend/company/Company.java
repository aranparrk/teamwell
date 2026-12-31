package com.teamwell.backend.company;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 운영자가 등록하는 기업(companies).
 */
@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "business_registration_no", nullable = false, length = 10)
    private String businessRegistrationNo;

    // 최초 인사 담당자 가입과 명부 등록이 끝난 뒤 발급되므로 그전에는 null이다.
    @Column(name = "company_code", length = 32)
    private String companyCode;

    // DB 기본값(CURRENT_TIMESTAMP)으로 채우므로 JPA는 쓰지 않는다.
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    // 최초 담당자 등록 전에는 기업코드를 발급하지 않는다.
    public Company(String name, String businessRegistrationNo) {
        this.name = name;
        this.businessRegistrationNo = businessRegistrationNo;
    }

    public void changeName(String name) {
        this.name = name;
    }

    /** 최초 담당자 가입 전에만 바꿀 수 있다. 가입 여부는 부르는 쪽에서 확인한다. */
    public void changeBusinessRegistrationNo(String businessRegistrationNo) {
        this.businessRegistrationNo = businessRegistrationNo;
    }
}
