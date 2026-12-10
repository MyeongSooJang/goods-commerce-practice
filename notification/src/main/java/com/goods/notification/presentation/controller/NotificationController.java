package com.goods.notification.presentation.controller;

import com.goods.notification.application.dto.NotificationResult;
import com.goods.notification.application.service.NotificationService;
import com.goods.notification.domain.entity.Notification;
import com.goods.notification.presentation.dto.ApiResponse;
import com.goods.notification.presentation.dto.NotificationUnreadCountResponse;
import com.goods.notification.presentation.dto.PagedResponse;
import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "알림", description = "알림 API")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "내 알림 목록 조회")
    public ResponseEntity<ApiResponse<PagedResponse<NotificationResult>>> getMyNotifications(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<Notification> notifications =
                notificationService.findMyNotifications(authenticatedMember.memberId(), page, size);
        return ResponseEntity.ok(ApiResponse.success(
                PagedResponse.convertPage(notifications, NotificationResult::from)
        ));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "읽지 않은 알림 개수 조회")
    public ResponseEntity<ApiResponse<NotificationUnreadCountResponse>> getUnreadCount(
            @CurrentMember AuthenticatedMember authenticatedMember
    ) {
        long unreadCount = notificationService.countUnreadNotifications(authenticatedMember.memberId());
        return ResponseEntity.ok(ApiResponse.success(new NotificationUnreadCountResponse(unreadCount)));
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "알림 읽음 처리")
    public ResponseEntity<ApiResponse<NotificationResult>> markAsRead(
            @CurrentMember AuthenticatedMember authenticatedMember,
            @PathVariable UUID notificationId
    ) {
        Notification notification = notificationService.markAsRead(authenticatedMember.memberId(), notificationId);
        return ResponseEntity.ok(ApiResponse.success(NotificationResult.from(notification)));
    }
}
