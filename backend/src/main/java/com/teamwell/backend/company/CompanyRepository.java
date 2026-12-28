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
     *
     * @return 저장했으면 1, 다른 기업이 쓰는 코드이거나 이미 코드가 있으면 0
     */
    default int assignCompanyCode(Long companyId, String code) {
        updateCompanyCodeIfEmpty(companyId, code);
        // MySQL 드라이버는 실제로 바뀐 행이 아니라 조건에 맞은 행 수를 돌려준다.
        // UNIQUE에 걸려 저장되지 않아도 1이 오므로, 저장된 값을 다시 세어 판단한다.
        return countByIdAndCompanyCode(companyId, code);
    }

    int countByIdAndCompanyCode(Long id, String companyCode);

    /** UPDATE IGNORE(MySQL)라 UNIQUE에 걸려도 예외가 나지 않아, 가입 트랜잭션 안에서 다시 시도할 수 있다. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE IGNORE companies SET company_code = :code "
            + "WHERE id = :companyId AND company_code IS NULL", nativeQuery = true)
    void updateCompanyCodeIfEmpty(@Param("companyId") Long companyId, @Param("code") String code);
}
