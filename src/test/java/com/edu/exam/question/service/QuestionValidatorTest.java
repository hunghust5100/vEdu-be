package com.edu.exam.question.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.edu.exam.content.model.ContentBlock.TextBlock;
import com.edu.exam.content.service.ContentBlockService;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.DragDropBlank;
import com.edu.exam.question.model.EssayPart;
import com.edu.exam.question.model.EssayRubricItem;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionOption;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.question.service.QuestionValidator.ValidatedQuestionData;
import com.edu.exam.storage.service.FileStorageService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class QuestionValidatorTest {

    @Mock
    private FileStorageService fileStorageService;

    private QuestionValidator validator;

    @BeforeEach
    void setUp() {
        validator = new QuestionValidator(new ContentBlockService(fileStorageService));
    }

    @Test
    void validatesAllSevenQuestionTypesSuccessfully() {
        // 1. SINGLE_CHOICE
        ValidatedQuestionData sc = validator.validateAndNormalize(
                QuestionType.SINGLE_CHOICE,
                List.of(new TextBlock("1 + 1 = ?")),
                new QuestionPayload.SingleChoicePayload(List.of(
                        new QuestionOption("A", List.of(new TextBlock("1"))),
                        new QuestionOption("B", List.of(new TextBlock("2")))
                ), true),
                new QuestionAnswer.SingleChoiceAnswer("B"),
                List.of(new TextBlock("1 + 1 = 2")),
                List.of("toan", "toan"),
                null
        );
        assertThat(sc.tags()).containsExactly("toan");

        // 2. MULTIPLE_CHOICE
        validator.validateAndNormalize(
                QuestionType.MULTIPLE_CHOICE,
                List.of(new TextBlock("Chọn các số nguyên tố:")),
                new QuestionPayload.MultipleChoicePayload(List.of(
                        new QuestionOption("A", List.of(new TextBlock("2"))),
                        new QuestionOption("B", List.of(new TextBlock("3"))),
                        new QuestionOption("C", List.of(new TextBlock("4")))
                ), true, true),
                new QuestionAnswer.MultipleChoiceAnswer(List.of("A", "B")),
                null,
                null,
                null
        );

        // 3. SHORT_ANSWER (with default payload when omitted)
        ValidatedQuestionData sa = validator.validateAndNormalize(
                QuestionType.SHORT_ANSWER,
                List.of(new TextBlock("Tính 1/2:")),
                null,
                new QuestionAnswer.ShortAnswerAnswer("0.5", List.of("1/2", "0,5"), null),
                null,
                null,
                null
        );
        assertThat(sa.payload()).isInstanceOf(QuestionPayload.ShortAnswerPayload.class);

        // 4. ESSAY
        validator.validateAndNormalize(
                QuestionType.ESSAY,
                List.of(new TextBlock("Cho hàm số y = x^2 - 2x.")),
                new QuestionPayload.EssayPayload(
                        List.of(new EssayPart("a", List.of(new TextBlock("Khảo sát hàm số")), BigDecimal.ONE, null, null, null)),
                        List.of(new EssayRubricItem(List.of(new TextBlock("Lập bảng biến thiên")), new BigDecimal("0.5"))),
                        500
                ),
                new QuestionAnswer.EssayAnswer(List.of(new TextBlock("Đỉnh (1, -1)"))),
                null,
                null,
                null
        );

        // 5. TRUE_FALSE (single statement)
        ValidatedQuestionData tf = validator.validateAndNormalize(
                QuestionType.TRUE_FALSE,
                List.of(new TextBlock("Trái đất quay quanh Mặt trời.")),
                null,
                new QuestionAnswer.TrueFalseAnswer(true),
                null,
                null,
                null
        );
        assertThat(tf.payload()).isInstanceOf(QuestionPayload.TrueFalsePayload.class);

        // 6. TRUE_FALSE_MULTI (multi-statement a, b, c, d)
        validator.validateAndNormalize(
                QuestionType.TRUE_FALSE_MULTI,
                List.of(new TextBlock("Cho hàm số f(x) = x^3 - 3x.")),
                new QuestionPayload.TrueFalseMultiPayload(List.of(
                        new QuestionOption("a", List.of(new TextBlock("f'(x) = 3x^2 - 3"))),
                        new QuestionOption("b", List.of(new TextBlock("f(0) = 1")))
                )),
                new QuestionAnswer.TrueFalseMultiAnswer(Map.of("a", true, "b", false)),
                null,
                null,
                null
        );

        // 7. DRAG_AND_DROP (2 blanks, 3 choices >= 2 blanks)
        ValidatedQuestionData dnd = validator.validateAndNormalize(
                QuestionType.DRAG_AND_DROP,
                List.of(new TextBlock("Nước sôi ở [[blank:1]] và đóng băng ở [[blank:2]].")),
                new QuestionPayload.DragAndDropPayload(
                        List.of(new DragDropBlank("1", "Ô 1", null), new DragDropBlank("2", "Ô 2", null)),
                        List.of(
                                new QuestionOption("c1", List.of(new TextBlock("$100^\\circ\\mathrm{C}$"))),
                                new QuestionOption("c2", List.of(new TextBlock("$0^\\circ\\mathrm{C}$"))),
                                new QuestionOption("c3", List.of(new TextBlock("$50^\\circ\\mathrm{C}$")))
                        ),
                        false
                ),
                new QuestionAnswer.DragAndDropAnswer(Map.of("1", "c1", "2", "c2")),
                null,
                null,
                null
        );
        assertThat(dnd.answer()).isInstanceOf(QuestionAnswer.DragAndDropAnswer.class);
    }

    @Test
    void dragAndDrop_rejectsChoicesFewerThanBlanks() {
        assertThatThrownBy(() -> validator.validateAndNormalize(
                QuestionType.DRAG_AND_DROP,
                List.of(new TextBlock("Điền [[blank:1]] và [[blank:2]].")),
                new QuestionPayload.DragAndDropPayload(
                        List.of(new DragDropBlank("1", null, null), new DragDropBlank("2", null, null)),
                        List.of(new QuestionOption("c1", List.of(new TextBlock("Chỉ có 1 đáp án")))),
                        false
                ),
                null,
                null,
                null,
                null
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_INVALID_PAYLOAD);
    }

    @Test
    void dragAndDrop_rejectsMissingPlaceholderInContent() {
        assertThatThrownBy(() -> validator.validateAndNormalize(
                QuestionType.DRAG_AND_DROP,
                List.of(new TextBlock("Chỉ có [[blank:1]] thôi.")),
                new QuestionPayload.DragAndDropPayload(
                        List.of(new DragDropBlank("1", null, null), new DragDropBlank("2", null, null)),
                        List.of(
                                new QuestionOption("c1", List.of(new TextBlock("A"))),
                                new QuestionOption("c2", List.of(new TextBlock("B")))
                        ),
                        false
                ),
                null,
                null,
                null,
                null
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_INVALID_PAYLOAD);
    }

    @Test
    void dragAndDrop_rejectsReusedChoiceWhenDisallowed() {
        assertThatThrownBy(() -> validator.validateAndNormalize(
                QuestionType.DRAG_AND_DROP,
                List.of(new TextBlock("Điền [[blank:1]] và [[blank:2]].")),
                new QuestionPayload.DragAndDropPayload(
                        List.of(new DragDropBlank("1", null, null), new DragDropBlank("2", null, null)),
                        List.of(
                                new QuestionOption("c1", List.of(new TextBlock("A"))),
                                new QuestionOption("c2", List.of(new TextBlock("B")))
                        ),
                        false
                ),
                new QuestionAnswer.DragAndDropAnswer(Map.of("1", "c1", "2", "c1")),
                null,
                null,
                null
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_INVALID_ANSWER);
    }

    @Test
    void singleChoice_rejectsAnswerKeyNotInOptions() {
        assertThatThrownBy(() -> validator.validateAndNormalize(
                QuestionType.SINGLE_CHOICE,
                List.of(new TextBlock("Câu hỏi")),
                new QuestionPayload.SingleChoicePayload(List.of(
                        new QuestionOption("A", List.of(new TextBlock("1"))),
                        new QuestionOption("B", List.of(new TextBlock("2")))
                ), true),
                new QuestionAnswer.SingleChoiceAnswer("D"),
                null,
                null,
                null
        ))
                .isInstanceOf(AppException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.QUESTION_INVALID_ANSWER);
    }
}
