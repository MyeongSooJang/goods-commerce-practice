package com.goods.payment.domain.entity;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * 서비스가 ID를 직접 만들어 넣는 엔티티의 공통 부모다.
 * ID가 이미 채워져 있어도 새로 만든 객체라고 Spring Data에 알려, save()가 merge가 아니라 persist를 타게 한다.
 * merge는 INSERT 전에 같은 ID가 있는지 조회하는 SELECT를 한 번 더 보내기 때문이다.
 */
@MappedSuperclass
public abstract class AssignedIdEntity implements Persistable<UUID> {

    @Transient
    private boolean newEntity = true;

    /**
     * 만들어진 뒤 아직 저장되지 않았으면 true다.
     */
    @Override
    public boolean isNew() {
        return newEntity;
    }

    /**
     * 저장이 끝났거나 DB에서 읽어 온 객체는 새 객체가 아니므로, 이후 save()는 기존 방식(merge, 변경 감지)을 따른다.
     */
    @PostPersist
    @PostLoad
    protected void markStored() {
        this.newEntity = false;
    }
}
