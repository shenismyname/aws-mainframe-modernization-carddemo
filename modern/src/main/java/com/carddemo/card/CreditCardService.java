package com.carddemo.card;

import com.carddemo.domain.Card;
import com.carddemo.repository.CardRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Java equivalent of {@code COCRDLIC} (CCLI list), {@code COCRDSLC} (CCDL detail),
 * and {@code COCRDUPC} (CCUP update) on {@code CARDDAT}/{@code CARDAIX}.
 */
@Service
public class CreditCardService {

    public static final int PAGE_SIZE = 7;

    public static final String MSG_INVALID_ACCT_FILTER =
            "ACCOUNT FILTER,IF SUPPLIED MUST BE A 11 DIGIT NUMBER";
    public static final String MSG_INVALID_CARD_FILTER =
            "CARD ID FILTER,IF SUPPLIED MUST BE A 16 DIGIT NUMBER";
    public static final String MSG_NO_RECORDS =
            "Did not find cards for this search condition";
    public static final String MSG_NAME_BLANK =
            "Card name not provided";
    public static final String MSG_NAME_NOT_ALPHA =
            "Card name can only contain alphabets and spaces";
    public static final String MSG_STATUS_INVALID =
            "Card Active Status must be Y or N";
    public static final String MSG_EXPIRY_MONTH_INVALID =
            "Card expiry month must be between 1 and 12";
    public static final String MSG_EXPIRY_YEAR_INVALID =
            "Invalid card expiry year";
    public static final String MSG_NO_CHANGES =
            "No change detected with respect to values fetched.";
    public static final String MSG_CHANGES_COMMITTED =
            "Changes committed to database";

    public record CardView(
            String cardNum,
            Long acctId,
            Integer cvvCd,
            String embossedName,
            String expirationDate,
            String activeStatus) {

        public static CardView from(Card card) {
            return new CardView(
                    card.getCardNum(),
                    card.getAcctId(),
                    card.getCvvCd(),
                    card.getEmbossedName(),
                    card.getExpirationDate(),
                    card.getActiveStatus());
        }
    }

    public record CardListPage(
            int pageNumber,
            boolean hasNextPage,
            boolean hasPrevPage,
            List<CardView> cards,
            String message) {
    }

    public record CardUpdateRequest(
            String embossedName,
            String activeStatus,
            Integer expiryMonth,
            Integer expiryYear) {
    }

    public record CardMutationResult(
            boolean success,
            int httpStatus,
            String message,
            CardView card) {

        public static CardMutationResult ok(String message, CardView card) {
            return new CardMutationResult(true, 200, message, card);
        }

        public static CardMutationResult error(int status, String message) {
            return new CardMutationResult(false, status, message, null);
        }
    }

    private final CardRepository cardRepository;

    public CreditCardService(CardRepository cardRepository) {
        this.cardRepository = cardRepository;
    }

    @Transactional(readOnly = true)
    public CardListPage listCards(String acctIdFilter, String cardNumFilter, int pageNumber) {
        Long acctId = null;
        if (acctIdFilter != null && !acctIdFilter.isBlank()) {
            String trimmed = acctIdFilter.trim();
            if (!isAllDigits(trimmed) || trimmed.length() > 11 || Long.parseLong(trimmed) == 0L) {
                throw new IllegalArgumentException(MSG_INVALID_ACCT_FILTER);
            }
            acctId = Long.parseLong(trimmed);
        }

        if (cardNumFilter != null && !cardNumFilter.isBlank()) {
            String trimmed = cardNumFilter.trim();
            if (!isAllDigits(trimmed) || trimmed.length() != 16) {
                throw new IllegalArgumentException(MSG_INVALID_CARD_FILTER);
            }
            Optional<Card> match = cardRepository.findById(trimmed);
            if (match.isPresent() && (acctId == null || acctId.equals(match.get().getAcctId()))) {
                return new CardListPage(1, false, false, List.of(CardView.from(match.get())), "");
            }
            return new CardListPage(1, false, false, List.of(), MSG_NO_RECORDS);
        }

        int page = Math.max(1, pageNumber);
        PageRequest pageable = PageRequest.of(page - 1, PAGE_SIZE);
        Slice<Card> slice = acctId != null
                ? cardRepository.findByAcctIdOrderByCardNumAsc(acctId, pageable)
                : cardRepository.findAllByOrderByCardNumAsc(pageable);

        List<CardView> items = slice.getContent().stream()
                .map(CardView::from)
                .toList();
        String msg = items.isEmpty() ? MSG_NO_RECORDS : "";
        return new CardListPage(page, slice.hasNext(), page > 1, items, msg);
    }

    @Transactional(readOnly = true)
    public Optional<CardView> getCard(String cardNum) {
        if (cardNum == null || !isAllDigits(cardNum.trim()) || cardNum.trim().length() != 16) {
            return Optional.empty();
        }
        return cardRepository.findById(cardNum.trim()).map(CardView::from);
    }

    @Transactional
    public CardMutationResult updateCard(String cardNum, CardUpdateRequest req) {
        if (cardNum == null || !isAllDigits(cardNum.trim()) || cardNum.trim().length() != 16) {
            return CardMutationResult.error(400, MSG_INVALID_CARD_FILTER);
        }
        Optional<Card> existingOpt = cardRepository.findById(cardNum.trim());
        if (existingOpt.isEmpty()) {
            return CardMutationResult.error(404, MSG_NO_RECORDS);
        }

        if (req == null || req.embossedName() == null || req.embossedName().trim().isEmpty()) {
            return CardMutationResult.error(400, MSG_NAME_BLANK);
        }
        String newName = req.embossedName().trim();
        if (!isAlphaOrSpace(newName)) {
            return CardMutationResult.error(400, MSG_NAME_NOT_ALPHA);
        }

        if (req.activeStatus() == null) {
            return CardMutationResult.error(400, MSG_STATUS_INVALID);
        }
        String newStatus = req.activeStatus().trim().toUpperCase(Locale.ROOT);
        if (!"Y".equals(newStatus) && !"N".equals(newStatus)) {
            return CardMutationResult.error(400, MSG_STATUS_INVALID);
        }

        if (req.expiryMonth() == null || req.expiryMonth() < 1 || req.expiryMonth() > 12) {
            return CardMutationResult.error(400, MSG_EXPIRY_MONTH_INVALID);
        }
        if (req.expiryYear() == null || req.expiryYear() < 1950 || req.expiryYear() > 2099) {
            return CardMutationResult.error(400, MSG_EXPIRY_YEAR_INVALID);
        }

        Card existing = existingOpt.get();
        int existingDay = 1;
        if (existing.getExpirationDate() != null && existing.getExpirationDate().length() >= 10) {
            String dayStr = existing.getExpirationDate().substring(8, 10);
            if (isAllDigits(dayStr)) {
                existingDay = Math.max(1, Integer.parseInt(dayStr));
            }
        }
        int maxDay = YearMonth.of(req.expiryYear(), req.expiryMonth()).lengthOfMonth();
        int clampedDay = Math.min(existingDay, maxDay);
        String newExpiry = String.format(Locale.ROOT, "%04d-%02d-%02d", req.expiryYear(), req.expiryMonth(), clampedDay);

        boolean changed = !newName.equalsIgnoreCase(existing.getEmbossedName())
                || !newStatus.equalsIgnoreCase(existing.getActiveStatus())
                || !newExpiry.equals(existing.getExpirationDate());
        if (!changed) {
            return CardMutationResult.error(400, MSG_NO_CHANGES);
        }

        existing.setEmbossedName(newName);
        existing.setActiveStatus(newStatus);
        existing.setExpirationDate(newExpiry);
        Card saved = cardRepository.save(existing);
        return CardMutationResult.ok(MSG_CHANGES_COMMITTED, CardView.from(saved));
    }

    private static boolean isAllDigits(String s) {
        if (s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static boolean isAlphaOrSpace(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == ' ')) {
                return false;
            }
        }
        return true;
    }
}
