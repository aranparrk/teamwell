package com.teamwell.backend.ops;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CompanyInvitationRepository
        extends JpaRepository<CompanyInvitation, Long> {

    /**
     * 토큰 해시로 초대 정보를 조회한다.
     */
    Optional<CompanyInvitation> findByTokenHash(byte[] tokenHash);

    /**
     * 사용되거나 취소되지 않은 초대 정보를 조회한다.
     */
    Optional<CompanyInvitation> findByTokenHashAndUsedAtIsNullAndRevokedAtIsNull(
            byte[] tokenHash
    );

    /** 운영자가 초대한 최초 담당자의 명부 ID. 가장 최근 초대를 기준으로 한다. */
    @Query("SELECT i.employee.id FROM CompanyInvitation i "
            + "WHERE i.employee.company.id = :companyId ORDER BY i.id DESC LIMIT 1")
    Optional<Long> findFirstAdminEmployeeId(Long companyId);

    /** 한 사람에게 보낸 초대 이력(오래된 순). */
    List<CompanyInvitation> findByEmployeeIdOrderByIdAsc(Long employeeId);
}
