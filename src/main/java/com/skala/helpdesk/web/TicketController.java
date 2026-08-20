package com.skala.helpdesk.web;

import com.skala.helpdesk.tools.TicketApprovalService;
import com.skala.helpdesk.tools.TicketApprovalService.TicketView;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketApprovalService approvals;

    public TicketController(TicketApprovalService approvals) {
        this.approvals = approvals;
    }

    @GetMapping
    public List<TicketView> mine(Principal principal,
                                 @RequestHeader(value = "X-User-Id", required = false) String userHeader) {
        return approvals.userTickets(UserIdentity.resolve(principal, userHeader));
    }

    @PostMapping("/approve")
    public TicketView approve(@RequestParam String requestId,
                              @RequestHeader("X-Admin-Token") String adminToken,
                              @RequestHeader(value = "X-Approver", defaultValue = "helpdesk-admin") String approver) {
        return approvals.approve(requestId, approver, adminToken);
    }

    @PostMapping("/reject")
    public TicketView reject(@RequestParam String requestId,
                             @RequestHeader("X-Admin-Token") String adminToken,
                             @RequestHeader(value = "X-Approver", defaultValue = "helpdesk-admin") String approver) {
        return approvals.reject(requestId, approver, adminToken);
    }
}
