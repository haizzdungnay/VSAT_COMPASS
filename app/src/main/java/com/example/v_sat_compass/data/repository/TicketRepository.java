package com.example.v_sat_compass.data.repository;

import com.example.v_sat_compass.data.api.ApiClient;
import com.example.v_sat_compass.data.api.TicketApi;
import com.example.v_sat_compass.data.model.Ticket;
import com.example.v_sat_compass.data.model.TicketCreateRequest;
import com.example.v_sat_compass.data.model.TicketUpdateRequest;

import java.util.ArrayList;
import java.util.List;

public class TicketRepository {

    private final TicketApi api;

    public TicketRepository() {
        this(ApiClient.getClient().create(TicketApi.class));
    }

    public TicketRepository(TicketApi api) {
        this.api = api;
    }

    public interface TicketCallback {
        void onSuccess(Ticket ticket);
        void onError(String message);
    }

    public interface TicketsCallback {
        void onSuccess(List<Ticket> tickets);
        void onError(String message);
    }

    public void createTicket(Long questionId, String message, TicketCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.createTicket(new TicketCreateRequest(questionId, message)),
                true,
                "Không gửi được báo lỗi",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }

    public void listTickets(String status, TicketsCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.listTickets(status, 0, 100),
                false,
                "Không tải được danh sách báo lỗi",
                "Lỗi kết nối",
                page -> callback.onSuccess(
                        page != null && page.getContent() != null
                                ? page.getContent()
                                : new ArrayList<>()
                ),
                callback::onError
        );
    }

    public void updateTicket(Long id, String status, String note, TicketCallback callback) {
        ApiCallHelper.enqueueSimple(
                api.updateTicket(id, new TicketUpdateRequest(status, note)),
                true,
                "Không cập nhật được báo lỗi",
                "Lỗi kết nối",
                callback::onSuccess,
                callback::onError
        );
    }
}
