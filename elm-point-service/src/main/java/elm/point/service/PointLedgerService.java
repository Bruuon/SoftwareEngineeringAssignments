package elm.point.service;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class PointLedgerService {

    public void earn(long userId, String sourceType, String sourceNo, int points, LocalDateTime expiresAt) {}
}
