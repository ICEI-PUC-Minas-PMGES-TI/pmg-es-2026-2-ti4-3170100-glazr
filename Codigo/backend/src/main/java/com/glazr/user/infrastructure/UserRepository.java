package com.glazr.user.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    Optional<UserEntity> findByEmailIgnoreCase(String email);

    @Query("select u.authorizationVersion from UserEntity u where u.id = :id and u.active = true")
    Optional<Long> findActiveAuthorizationVersionById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.id = :id")
    Optional<UserEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select distinct u from UserEntity u
            where (:query = '' or lower(u.email) like lower(concat('%', :query, '%'))
                or lower(u.displayName) like lower(concat('%', :query, '%')))
              and (:active is null or u.active = :active)
            """)
    Page<UserEntity> search(@Param("query") String query, @Param("active") Boolean active, Pageable pageable);

    @Query("""
            select count(distinct u.id) from UserEntity u join u.accessProfiles p
            where u.active = true and p.id = :profileId
            """)
    long countActiveByProfileId(@Param("profileId") UUID profileId);

    boolean existsByAccessProfilesId(UUID profileId);

    @Query("select distinct u.id from UserEntity u join u.accessProfiles p where p.id = :profileId")
    List<UUID> findIdsByAccessProfileId(@Param("profileId") UUID profileId);

    @Modifying
    @Query(value = """
            update users set authorization_version = authorization_version + 1,
                version = version + 1, updated_at = :now
            where id in (
                select user_id from user_access_profiles where access_profile_id = :profileId
            )
            """, nativeQuery = true)
    int rotateAuthorizationVersionsByProfileId(@Param("profileId") UUID profileId, @Param("now") Instant now);
}
