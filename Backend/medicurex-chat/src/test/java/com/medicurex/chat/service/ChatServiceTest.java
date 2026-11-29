package com.medicurex.chat.service;

import com.medicurex.chat.client.AppointmentLookupService;
import com.medicurex.chat.client.ApprovedDoctorDirectory;
import com.medicurex.chat.client.ProfileDirectoryService;
import com.medicurex.chat.dto.CreateConversationRequest;
import com.medicurex.chat.dto.CreateMessageRequest;
import com.medicurex.chat.exception.ApiException;
import com.medicurex.chat.model.Conversation;
import com.medicurex.chat.model.ConversationStatus;
import com.medicurex.chat.model.Message;
import com.medicurex.chat.repository.ConversationRepository;
import com.medicurex.chat.repository.MessageRepository;
import com.medicurex.chat.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock private ConversationRepository conversationRepository;
    @Mock private MessageRepository messageRepository;
    @Mock private AppointmentLookupService appointmentLookupService;
    @Mock private ProfileDirectoryService profileDirectoryService;

    private ChatService service;
    private final AuthenticatedUser patient = new AuthenticatedUser(11L, "patient@example.test", "PATIENT");

    @BeforeEach
    void setUp() {
        service = new ChatService(conversationRepository, messageRepository, appointmentLookupService,
                profileDirectoryService);
    }

    @Test
    void shouldCreateActiveConversationForPatientAndApprovedDoctor() {
        ApprovedDoctorDirectory doctor = new ApprovedDoctorDirectory();
        doctor.setAuthUserId(22L);
        when(profileDirectoryService.requireApprovedDoctor(7L)).thenReturn(doctor);
        when(conversationRepository.lockByConversationKey("11:22:NONE")).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(call -> call.getArgument(0));
        CreateConversationRequest request = new CreateConversationRequest();
        request.setDoctorProfileId(7L);

        ConversationCreateResult result = service.createConversation(patient, request);

        assertTrue(result.created());
        ArgumentCaptor<Conversation> captor = ArgumentCaptor.forClass(Conversation.class);
        verify(conversationRepository).save(captor.capture());
        assertEquals(11L, captor.getValue().getPatientUserId());
        assertEquals(22L, captor.getValue().getDoctorUserId());
        assertEquals(ConversationStatus.ACTIVE, captor.getValue().getStatus());
    }

    @Test
    void shouldRejectMessageWhenConversationIsClosed() {
        Conversation conversation = conversation(11L, 22L, ConversationStatus.CLOSED);
        when(conversationRepository.findById(5L)).thenReturn(Optional.of(conversation));
        CreateMessageRequest request = new CreateMessageRequest();
        request.setBody("hello");

        ApiException error = assertThrows(ApiException.class, () -> service.sendMessage(patient, 5L, request));

        assertEquals(409, error.getStatus().value());
        verify(messageRepository, never()).save(any());
    }

    @Test
    void shouldTrimMessageBeforeSaving() {
        Conversation conversation = conversation(11L, 22L, ConversationStatus.ACTIVE);
        when(conversationRepository.findById(5L)).thenReturn(Optional.of(conversation));
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(call -> call.getArgument(0));
        when(messageRepository.save(any(Message.class))).thenAnswer(call -> call.getArgument(0));
        CreateMessageRequest request = new CreateMessageRequest();
        request.setBody("  follow-up  ");

        service.sendMessage(patient, 5L, request);

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).save(captor.capture());
        assertEquals("follow-up", captor.getValue().getBody());
        assertEquals(11L, captor.getValue().getSenderUserId());
    }

    @Test
    void shouldDenyConversationAccessToNonParticipant() {
        when(conversationRepository.findById(5L)).thenReturn(Optional.of(conversation(11L, 22L,
                ConversationStatus.ACTIVE)));

        ApiException error = assertThrows(ApiException.class,
                () -> service.get(new AuthenticatedUser(33L, "other@example.test", "PATIENT"), 5L));

        assertEquals(403, error.getStatus().value());
    }

    @Test
    void shouldReturnExistingActiveConversationWithoutCreatingAnother() {
        ApprovedDoctorDirectory doctor = new ApprovedDoctorDirectory();
        doctor.setAuthUserId(22L);
        Conversation existing = conversation(11L, 22L, ConversationStatus.ACTIVE);
        when(profileDirectoryService.requireApprovedDoctor(7L)).thenReturn(doctor);
        when(conversationRepository.lockByConversationKey("11:22:NONE")).thenReturn(Optional.of(existing));
        CreateConversationRequest request = new CreateConversationRequest();
        request.setDoctorProfileId(7L);

        ConversationCreateResult result = service.createConversation(patient, request);

        assertFalse(result.created());
        verify(conversationRepository, never()).save(any());
    }

    @Test
    void shouldRejectBlankMessage() {
        when(conversationRepository.findById(5L)).thenReturn(Optional.of(conversation(11L, 22L,
                ConversationStatus.ACTIVE)));
        CreateMessageRequest request = new CreateMessageRequest();
        request.setBody("  ");

        ApiException error = assertThrows(ApiException.class, () -> service.sendMessage(patient, 5L, request));

        assertEquals(400, error.getStatus().value());
        verify(messageRepository, never()).save(any());
    }

    @Test
    void shouldReturnNumberOfMessagesMarkedRead() {
        when(conversationRepository.findById(5L)).thenReturn(Optional.of(conversation(11L, 22L,
                ConversationStatus.ACTIVE)));
        when(messageRepository.markOtherPartyMessagesRead(org.mockito.ArgumentMatchers.eq(5L),
                org.mockito.ArgumentMatchers.eq(11L), any())).thenReturn(3);

        var response = service.markRead(patient, 5L);

        assertEquals(5L, response.getConversationId());
        assertEquals(3, response.getMarkedRead());
    }

    private Conversation conversation(Long patientId, Long doctorId, ConversationStatus status) {
        Conversation conversation = new Conversation();
        conversation.setPatientUserId(patientId);
        conversation.setDoctorUserId(doctorId);
        conversation.setStatus(status);
        return conversation;
    }
}
