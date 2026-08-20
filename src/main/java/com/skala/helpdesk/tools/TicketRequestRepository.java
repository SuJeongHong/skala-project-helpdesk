package com.skala.helpdesk.tools;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRequestRepository extends JpaRepository<TicketRequest, String> {
    Optional<TicketRequest> findFirstByOrderIdAndUserIdAndTypeAndStatusOrderByCreatedAtDesc(
            String orderId, String userId, String type, String status);
    List<TicketRequest> findByUserIdOrderByCreatedAtDesc(String userId);
}
