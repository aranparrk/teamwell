package com.teamwell.backend.company;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findByCompanyCode(String companyCode);

    boolean existsByBusinessRegistrationNo(String businessRegistrationNo);

    /**
     * 기업코드가 비어 있을 때만 저장한다.
     * UPDATE IGNORE(MySQL)라 UNIQUE에 걸려도 예외 없이 0건이 되어, 가입 트랜잭션 안에서 다시 시도할 수 있다.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE IGNORE companies SET company_code = :code "
            + "WHERE id = :companyId AND company_code IS NULL", nativeQuery = true)
    int assignCompanyCode(@Param("companyId") Long companyId, @Param("code") String code);
}
