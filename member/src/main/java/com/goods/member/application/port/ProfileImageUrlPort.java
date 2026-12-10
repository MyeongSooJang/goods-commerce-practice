package com.goods.member.application.port;

/**
 * 프로필 이미지 저장소의 객체 키를 다룬다.
 */
public interface ProfileImageUrlPort {

    /** 프로필 이미지 경로 아래의 키인지 확인한다. */
    boolean isSupportedKey(String objectKey);

    /** 객체 키로 조회용 URL을 만든다. 키가 비어 있으면 null을 반환한다. */
    String resolve(String objectKey);
}
