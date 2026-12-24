package com.ecommerce.backend.infrastructure.repository;

import com.ecommerce.backend.domain.entity.UserSecurityToken;
import com.ecommerce.backend.domain.entity.UserSecurityToken.Purpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface UserSecurityTokenRepository extends JpaRepository<UserSecurityToken, Long> {

    @Modifying
    @Query("delete from UserSecurityToken t where t.userId = :userId and t.purpose = :purpose")
    void deleteAll(Long userId, Purpose purpose);

    /** Tek sorguda silindiği için aynı kodu eş zamanlı kullanan iki istekten yalnızca biri 1 alır. */
    @Modifying
    @Query("delete from UserSecurityToken t where t.userId = :userId and t.purpose = :purpose "
            + "and t.tokenHash = :tokenHash and t.expiresAt > :now")
    int deleteValid(Long userId, Purpose purpose, String tokenHash, LocalDateTime now);
}
