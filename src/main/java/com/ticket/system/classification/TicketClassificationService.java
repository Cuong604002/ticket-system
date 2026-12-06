package com.ticket.system.classification;

import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

@Service
public class TicketClassificationService {

    private final Map<String, String[]> keywords = Map.of(
            "PAYMENT", new String[]{
                    "thanh toán",
                    "thanh toan",
                    "chuyển khoản",
                    "chuyen khoan",
                    "hoàn tiền",
                    "hoan tien",
                    "payment",
                    "refund"
            },

            "ACCOUNT", new String[]{
                    "đăng nhập",
                    "dang nhap",
                    "mật khẩu",
                    "mat khau",
                    "tài khoản",
                    "tai khoan",
                    "login",
                    "password"
            },

            "TECHNICAL", new String[]{
                    "website",
                    "ứng dụng",
                    "ung dung",
                    "bị lỗi",
                    "bi loi",
                    "không tải được",
                    "khong tai duoc",
                    "error",
                    "crash"
            }
    );

    public ClassificationResult classify(String content) {

        if (content == null || content.isBlank()) {
            return new ClassificationResult("UNCATEGORIZED", 0.0);
        }

        String text = content.toLowerCase(Locale.ROOT);

        int paymentCount = countKeywords(text, "PAYMENT");
        int accountCount = countKeywords(text, "ACCOUNT");
        int technicalCount = countKeywords(text, "TECHNICAL");

        int totalMatches =
                paymentCount + accountCount + technicalCount;

        if (totalMatches == 0) {
            return new ClassificationResult("UNCATEGORIZED", 0.0);
        }

        int maxCount = Math.max(
                paymentCount,
                Math.max(accountCount, technicalCount)
        );

        int numberOfWinningCategories = 0;

        if (paymentCount == maxCount) {
            numberOfWinningCategories++;
        }

        if (accountCount == maxCount) {
            numberOfWinningCategories++;
        }

        if (technicalCount == maxCount) {
            numberOfWinningCategories++;
        }

        // Nếu nhiều nhóm có số từ khóa cao nhất bằng nhau
        // thì không tự động chọn nhóm nào.
        if (numberOfWinningCategories > 1) {
            return new ClassificationResult("UNCATEGORIZED", 0.0);
        }

        String category;

        if (paymentCount == maxCount) {
            category = "PAYMENT";
        } else if (accountCount == maxCount) {
            category = "ACCOUNT";
        } else {
            category = "TECHNICAL";
        }

        double matchScore = (double) maxCount / totalMatches;

        return new ClassificationResult(category, matchScore);
    }

    private int countKeywords(String text, String category) {

        int count = 0;

        String[] categoryKeywords = keywords.get(category);

        for (String keyword : categoryKeywords) {

            if (text.contains(keyword)) {
                count++;
            }
        }

        return count;
    }
}