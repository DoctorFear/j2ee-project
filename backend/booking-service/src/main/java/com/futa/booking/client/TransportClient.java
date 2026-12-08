// Đọc dữ liệu vận tải qua các API hiện có
package com.futa.booking.client;

import com.futa.booking.config.BookingProperties;
import com.futa.booking.exception.BusinessException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

@Component
@RequiredArgsConstructor
public class TransportClient {
  private final BookingProperties properties;
  private final ObjectMapper mapper;
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  // Đọc danh mục vận tải và kiểm tra định dạng phản hồi
  public List<JsonNode> list(String resource) {
    JsonNode data = get(resource);
    if (!data.isArray()) throw unavailable();

    List<JsonNode> result = new ArrayList<>();
    data.forEach(result::add);

    return result;
  }

  public JsonNode detail(String resource, long id) {
    JsonNode data = get(resource + "/" + id);
    if (!data.isObject()) throw unavailable();

    return data;
  }

  private JsonNode get(String path) {
    try {
      var request =
          HttpRequest.newBuilder(URI.create(properties.getTransportUrl() + "/" + path))
              .timeout(Duration.ofSeconds(10))
              .GET()
              .build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() == 404) {
        throw new BusinessException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Không tìm thấy dữ liệu vận tải.");
      }
      
      if (response.statusCode() != 200) throw new IllegalStateException();

      JsonNode data = mapper.readTree(response.body()).get("data");
      if (data == null) throw new IllegalStateException();
      return data;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw unavailable();
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw unavailable();
    }
  }

    public Optional<JsonNode> findTrip(String tripCode) {
        if (tripCode == null || tripCode.isBlank()) {
            return Optional.empty();
        }
        return list("trips").stream()
                .filter(trip -> tripCode.equalsIgnoreCase(trip.path("code").asText()))
                .findFirst();
    }

    public Optional<String> findTripStatus(String tripCode) {
        return findTrip(tripCode)
                .map(trip -> trip.path("status").asText(""))
                .filter(status -> !status.isBlank());
    }

  // Kiểm tra tài xế (dùng chính JWT của tài xế) có được phân công phụ trách chuyến tripCode hay không
  public boolean isDriverAssignedToTrip(String tripCode, String bearerToken) {
    if (tripCode == null || tripCode.isBlank() || bearerToken == null || bearerToken.isBlank()) {
      return false;
    }
    try {
      var request =
          HttpRequest.newBuilder(URI.create(properties.getTransportUrl() + "/driver/trips?includeStopCounts=false"))
              .timeout(Duration.ofSeconds(10))
              .header("Authorization", "Bearer " + bearerToken)
              .GET()
              .build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() >= 500) {
        throw unavailable();
      }
      if (response.statusCode() != 200) {
        return false;
      }
      JsonNode data = mapper.readTree(response.body()).get("data");
      if (data == null || !data.isArray()) {
        return false;
      }
      for (JsonNode trip : data) {
        if (tripCode.equalsIgnoreCase(trip.path("tripCode").asText())) {
          return true;
        }
      }
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw unavailable();
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw unavailable();
    }
  }

  private BusinessException unavailable() {
    return new BusinessException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "TRANSPORT_UNAVAILABLE",
        "Không đọc được dữ liệu chuyến xe. Vui lòng thử lại.");
  }
}
