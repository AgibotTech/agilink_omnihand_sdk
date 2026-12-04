// Copyright (c) 2026, Agibot Co., Ltd.
// AGILINK OmniHand SDK is licensed under Mulan PSL v2.

#include <gtest/gtest.h>

#include <algorithm>
#include <charconv>
#include <chrono>
#include <cctype>
#include <iomanip>
#include <iostream>
#include <limits>
#include <memory>
#include <optional>
#include <stdexcept>
#include <string>
#include <type_traits>
#include <utility>
#include <vector>

#include "agilink_logger.h"
#include "omnihand/device_context.h"
#include "omnihand/i_o10_tactile_sensor_1d.h"
#include "omnihand/i_tactile_sensor_1d_u16.h"
#include "omnihand/i_tactile_sensor_3d_i16.h"
#include "omnihand/omnihand_2025.h"
#include "omnihand/omnihand_pro_2025.h"
#ifdef BUILD_OMNIHAND_3_LITE
#include "omnihand/omnihand_3_lite.h"
#endif
#ifdef BUILD_OMNIHAND_3_ULTRA_M
#include "omnihand/omnihand_3_ultra_m.h"
#endif
#ifdef BUILD_OMNI_PICKER_3
#include "omnihand/omnipicker_3.h"
#endif

namespace {

constexpr std::chrono::seconds kPhaseDuration{60};
constexpr std::chrono::milliseconds kSlowRequestThreshold{10};

struct Options {
  std::string product = "o10";
  std::string device = "hcan";
  std::string hand_type = "right";
  std::string port;
  std::string can_interface = "can0";
  uint8_t adapter_index = 0;
  uint8_t channel = 0;
  uint8_t device_id = 0;
  int control_interval_ms = 1;
  int multi_interval_ms = 5;
  int recv_timeout_ms = 200;
};

Options g_options;

std::string Lower(std::string text) {
  std::transform(text.begin(), text.end(), text.begin(), [](unsigned char c) {
    return static_cast<char>(std::tolower(c));
  });
  return text;
}

int ParseNumber(const std::string& text, int maximum) {
  int value = 0;
  const auto parsed = std::from_chars(text.data(), text.data() + text.size(), value);
  if (parsed.ec != std::errc{} || parsed.ptr != text.data() + text.size()
      || value < 0 || value > maximum) {
    throw std::invalid_argument("Invalid number: " + text);
  }
  return value;
}

void PrintUsage(const char* program) {
  std::cout << "Usage: " << program << " [options] [--gtest_filter=...]\n"
      << "  --product NAME       O10 | O12 | H3L-S | H3L-M | H3UM | OP3 (default: O10)\n"
      << "  -d, --device NAME    hcan | zlgcan | pcan | socketcan | usb | rs485\n"
      << "                       (default: hcan; PCAN is Windows-only)\n"
      << "  --hand-type SIDE     right | left (default: right)\n"
      << "  -i INDEX             CAN adapter index (default: 0)\n"
      << "  -c CHANNEL           CAN channel index (default: 0)\n"
      << "  -p PORT              Serial port; required for usb/rs485\n"
      << "  --can-if IFACE       SocketCAN interface (default: can0; Linux-only)\n"
      << "  --device-id ID       Address [0,127]; 0 uses SDK default/discovery\n"
      << "  --control-interval MS  SDK request interval for control (default: 1)\n"
      << "  --multi-interval MS    SDK request interval for tactile (default: 5)\n"
      << "  -t MS                Receive timeout (default: 200)\n"
      << "  -h, --help           Show this help\n"
      << "Each phase runs for " << kPhaseDuration.count()
      << " seconds; an in-flight request finishes normally.\n"
      << "No per-request output during measurement. API timing includes SDK interval waits.\n"
      << "Each phase reports the count/percentage of requests exceeding 10 ms, including the first,\n"
      << "and whether the first request exceeded 10 ms.\n"
      << "Slow request details include the 1-based index and duration.\n"
      << "Products/transports without multi-frame tactile support skip that phase.\n";
}

void ParseOptions(int argc, char** argv) {
  for (int i = 1; i < argc; ++i) {
    const std::string argument = argv[i];
    const auto separator = argument.find('=');
    const auto key = argument.substr(0, separator);
    if (separator == std::string::npos && i + 1 == argc) {
      throw std::invalid_argument("Missing value for " + key);
    }
    const std::string value = separator == std::string::npos
        ? argv[++i] : argument.substr(separator + 1);
    if (value.empty()) {
      throw std::invalid_argument("Empty value for " + key);
    }
    if (key == "--product") {
      g_options.product = Lower(value);
    } else if (key == "-d" || key == "--device") {
      g_options.device = Lower(value);
    } else if (key == "--hand-type") {
      g_options.hand_type = Lower(value);
    } else if (key == "-i") {
      g_options.adapter_index = static_cast<uint8_t>(ParseNumber(value, 255));
    } else if (key == "-c") {
      g_options.channel = static_cast<uint8_t>(ParseNumber(value, 255));
    } else if (key == "-p") {
      g_options.port = value;
    } else if (key == "--can-if") {
      g_options.can_interface = value;
    } else if (key == "--device-id") {
      g_options.device_id = static_cast<uint8_t>(ParseNumber(value, 127));
    } else if (key == "--control-interval") {
      g_options.control_interval_ms = ParseNumber(value, std::numeric_limits<int>::max());
    } else if (key == "--multi-interval") {
      g_options.multi_interval_ms = ParseNumber(value, std::numeric_limits<int>::max());
    } else if (key == "-t") {
      g_options.recv_timeout_ms = ParseNumber(value, 60000);
      if (g_options.recv_timeout_ms == 0) {
        throw std::invalid_argument("Receive timeout must be positive");
      }
    } else {
      throw std::invalid_argument("Unknown option: " + key);
    }
  }
  if (g_options.hand_type != "left" && g_options.hand_type != "right") {
    throw std::invalid_argument("--hand-type must be left or right");
  }
}

std::shared_ptr<agilink::omnihand::DeviceContext> MakeContext() {
  auto context = std::make_shared<agilink::omnihand::DeviceContext>();
  context->hand_type = g_options.hand_type == "right"
      ? agilink::omnihand::HandType::RIGHT : agilink::omnihand::HandType::LEFT;
  context->device_id = g_options.device_id;
  if (g_options.device == "hcan" || g_options.device == "zlgcan"
      || g_options.device == "pcan") {
#if !defined(_WIN32) && !defined(__APPLE__)
    if (g_options.device == "pcan") {
      throw std::invalid_argument("On Linux use -d socketcan --can-if can0 for PCAN");
    }
#endif
    agilink::omnihand::CanConnectionInfo can;
    if (g_options.device == "hcan") {
      can.adapter = agilink::omnihand::CanConnectionInfo::UsbCanAdapter::HCAN;
    } else if (g_options.device == "pcan") {
      can.adapter = agilink::omnihand::CanConnectionInfo::UsbCanAdapter::PCAN;
    }
    can.adapter_index = g_options.adapter_index;
    can.channel = g_options.channel;
    context->can = std::move(can);
  } else if (g_options.device == "socketcan") {
#ifdef __linux__
    context->socket_can = g_options.can_interface;
#else
    throw std::invalid_argument("SocketCAN is Linux-only");
#endif
  } else if (g_options.device == "usb" || g_options.device == "rs485") {
    if (g_options.port.empty()) {
      throw std::invalid_argument("Set -p PORT for usb/rs485");
    }
    context->serial = agilink::omnihand::SerialConnectionInfo{
        g_options.device == "usb"
            ? agilink::omnihand::SerialConnectionInfo::Mode::USB
            : agilink::omnihand::SerialConnectionInfo::Mode::RS485,
        g_options.port};
  } else {
    throw std::invalid_argument("Unsupported transport: " + g_options.device);
  }
  return context;
}

std::unique_ptr<agilink::omnihand::OmniHand> CreateHand() {
  auto context = MakeContext();
  const auto& product = g_options.product;
  if (product == "o10" || product == "omnihand_2025") {
    return agilink::omnihand::OmniHand2025::CreateHand(std::move(context));
  }
  if (product == "o12" || product == "omnihand_pro_2025") {
    return agilink::omnihand::OmniHandPro2025::CreateHand(std::move(context));
  }
#ifdef BUILD_OMNIHAND_3_LITE
  if (product == "h3l" || product == "h3l-s" || product == "h3l-m"
      || product == "omnihand_3_lite") {
    context->h3l_model = product == "h3l-m"
        ? agilink::omnihand::h3l::H3LModel::H3L_M
        : agilink::omnihand::h3l::H3LModel::H3L_S;
    return agilink::omnihand::OmniHand3Lite::CreateHand(std::move(context));
  }
#endif
#ifdef BUILD_OMNIHAND_3_ULTRA_M
  if (product == "h3um" || product == "omnihand_3_ultra_m") {
    return agilink::omnihand::OmniHand3UltraM::CreateHand(std::move(context));
  }
#endif
#ifdef BUILD_OMNI_PICKER_3
  if (product == "op3" || product == "omnipicker_3") {
    return agilink::omnihand::OmniPicker3::CreateHand(std::move(context));
  }
#endif
  throw std::invalid_argument("Unsupported or disabled product: " + product);
}

struct SlowRequest {
  size_t attempt;
  double elapsed_ms;
};

struct TimingStats {
  size_t attempts = 0;
  size_t failures = 0;
  size_t exceptions = 0;
  double api_total_ms = 0;
  double min_ms = std::numeric_limits<double>::max();
  double max_ms = 0;
  double total_ms = 0;
  std::vector<SlowRequest> slow_requests;
};

template <class Request, class Validate>
TimingStats Measure(Request request, Validate validate) {
  TimingStats stats;
  // Reserve before timing, including room for the final in-flight request.
  stats.slow_requests.reserve(kPhaseDuration / kSlowRequestThreshold + 1);
  agilink::AgilinkLogger::get().set_min_level(agilink::LogLevel::MAX_LEVEL);
  agilink::AgilinkLogger::get().flush();
  const auto phase_start = std::chrono::steady_clock::now();
  const auto deadline = phase_start + kPhaseDuration;
  while (std::chrono::steady_clock::now() < deadline) {
    std::optional<decltype(request())> reply;
    const auto start = std::chrono::steady_clock::now();
    try {
      reply.emplace(request());
    } catch (const std::exception&) {
      ++stats.exceptions;
    }
    const auto end = std::chrono::steady_clock::now();
    const double elapsed_ms = std::chrono::duration<double, std::milli>(end - start).count();
    ++stats.attempts;
    stats.api_total_ms += elapsed_ms;
    stats.min_ms = std::min(stats.min_ms, elapsed_ms);
    stats.max_ms = std::max(stats.max_ms, elapsed_ms);
    if (end - start > kSlowRequestThreshold) {
      stats.slow_requests.push_back({stats.attempts, elapsed_ms});
    }
    if (!reply || !validate(*reply)) {
      ++stats.failures;
    }
  }
  stats.total_ms = std::chrono::duration<double, std::milli>(
      std::chrono::steady_clock::now() - phase_start).count();
  agilink::AgilinkLogger::get().set_min_level(agilink::LogLevel::INFO);
  return stats;
}

void PrintStats(const char* phase, int requested_interval, int effective_interval,
                const TimingStats& stats) {
  std::cout << std::fixed << std::setprecision(3)
      << "\n" << phase << ": requested_interval_ms=" << requested_interval
      << ", effective_interval_ms=" << effective_interval << '\n'
      << "  attempts=" << stats.attempts
      << ", successful=" << stats.attempts - stats.failures
      << ", failed=" << stats.failures << ", exceptions=" << stats.exceptions << '\n'
      << "  total_ms=" << stats.total_ms << ", api_total_ms=" << stats.api_total_ms
      << ", other_ms=" << stats.total_ms - stats.api_total_ms << '\n';
  if (stats.attempts != 0) {
    std::cout << "  api_ms (all attempts): min=" << stats.min_ms
        << ", max=" << stats.max_ms << ", mean=" << stats.api_total_ms / stats.attempts << '\n';
  }
  const double slow_percentage = stats.attempts == 0
      ? 0.0 : 100.0 * stats.slow_requests.size() / stats.attempts;
  const bool first_request_slow = !stats.slow_requests.empty()
      && stats.slow_requests.front().attempt == 1;
  std::cout << "  slow_requests (api_ms > " << kSlowRequestThreshold.count()
      << "): count=" << stats.slow_requests.size() << ", ratio=" << slow_percentage
      << "%, first_request_slow=" << (first_request_slow ? "yes" : "no") << '\n';
  for (const auto& slow : stats.slow_requests) {
    std::cout << "    request=" << slow.attempt << ", api_ms=" << slow.elapsed_ms << '\n';
  }
  EXPECT_GT(stats.attempts, 0u);
  EXPECT_EQ(stats.failures, 0u);
}

agilink::omnihand::Finger SensorId(const agilink::omnihand::TactileSensorData& data) {
  return data.sensor_id_;
}
agilink::omnihand::Finger SensorId(const agilink::omnihand::TactileSensorDataU16& data) {
  return data.sensor_id_;
}
agilink::omnihand::Finger SensorId(const agilink::omnihand::TactileSensorData3DI16& data) {
  return data.sensor_id;
}
size_t PointCount(const agilink::omnihand::TactileSensorData& data) {
  return data.data_.size();
}
size_t PointCount(const agilink::omnihand::TactileSensorDataU16& data) {
  return data.data_.size();
}
size_t PointCount(const agilink::omnihand::TactileSensorData3DI16& data) {
  return data.points.size();
}

template <class Sensor>
void MeasureTactile(Sensor& sensor, int effective_interval) {
  const bool initialized = sensor.InitTactilePointsMap();
  // O10 retains cached/default point counts when the metadata query fails.
  constexpr bool has_default_points =
      std::is_same_v<Sensor, agilink::omnihand::IO10TactileSensor1D>;
  ASSERT_TRUE(initialized || has_default_points)
      << "Failed to initialize tactile metadata; no multi-frame measurement performed";
  if (!initialized) {
    std::cout << "O10 tactile metadata query failed; using cached/default point counts.\n";
  }
  const auto order = sensor.GetSensorOrder();
  ASSERT_FALSE(order.empty());
  std::vector<size_t> point_counts;
  for (const auto finger : order) {
    const size_t count = sensor.GetNumOfTactilePoints(finger);
    ASSERT_GT(count, 0u);
    point_counts.push_back(count);
  }
  const auto stats = Measure([&sensor] { return sensor.GetAllTactileSensorDataRaw(); },
      [&](const auto& reply) {
        if (reply.size() != order.size()) {
          return false;
        }
        for (size_t i = 0; i < order.size(); ++i) {
          if (SensorId(reply[i]) != order[i] || PointCount(reply[i]) != point_counts[i]) {
            return false;
          }
        }
        return true;
      });
  PrintStats("Multi-frame tactile", g_options.multi_interval_ms, effective_interval, stats);
}

class CommunicationStressTest : public ::testing::Test {
 public:
  static void SetUpTestSuite() {
    hand_ = CreateHand();
    ASSERT_NE(hand_, nullptr) << "Failed to initialize " << g_options.product;
    hand_->SetFrameRecvTimeout(g_options.recv_timeout_ms);
    hand_->SetRequestInterval(g_options.control_interval_ms);
    // Reuse one measured target throughout; do not alternate motion presets.
    initial_positions_ = hand_->GetAllJointMotorPosi();
    ASSERT_FALSE(initial_positions_.empty());
    ASSERT_EQ(initial_positions_.size(), hand_->GetDoA());
  }

  static void TearDownTestSuite() {
    hand_.reset();
  }

 protected:
  inline static std::unique_ptr<agilink::omnihand::OmniHand> hand_;
  inline static std::vector<int16_t> initial_positions_;
};

TEST_F(CommunicationStressTest, ControlRoundTrip) {
  hand_->SetRequestInterval(g_options.control_interval_ms);
  const auto stats = Measure([] { return hand_->SetAllJointMotorPosi(initial_positions_); },
      [](const auto& reply) { return reply.size() == initial_positions_.size(); });
  PrintStats("All-axis position control", g_options.control_interval_ms,
              hand_->GetRequestInterval(), stats);
}

TEST_F(CommunicationStressTest, MultiFrameTactile) {
  if (g_options.product == "o12" || g_options.product == "omnihand_pro_2025"
      || (g_options.device == "usb" && (g_options.product == "o10"
          || g_options.product == "omnihand_2025"))) {
    GTEST_SKIP() << "This product/transport has no multi-frame raw tactile query";
  }
  hand_->SetRequestInterval(g_options.multi_interval_ms);
  const int effective_interval = hand_->GetRequestInterval();
  if (auto* sensor = dynamic_cast<agilink::omnihand::IO10TactileSensor1D*>(hand_.get())) {
    MeasureTactile(*sensor, effective_interval);
  } else if (auto* sensor = dynamic_cast<agilink::omnihand::ITactileSensor1DU16*>(hand_.get())) {
    MeasureTactile(*sensor, effective_interval);
  } else if (auto* sensor = dynamic_cast<agilink::omnihand::ITactileSensor3DI16*>(hand_.get())) {
    MeasureTactile(*sensor, effective_interval);
  } else {
    GTEST_SKIP() << "No multi-frame raw tactile interface";
  }
}

}  // namespace

int main(int argc, char** argv) {
  for (int i = 1; i < argc; ++i) {
    if (std::string(argv[i]) == "--help" || std::string(argv[i]) == "-h") {
      PrintUsage(argv[0]);
      return 0;
    }
  }
  ::testing::InitGoogleTest(&argc, argv);
  try {
    ParseOptions(argc, argv);
    std::cout << "product=" << g_options.product << ", transport=" << g_options.device
        << ", hand=" << g_options.hand_type << ", adapter=" << +g_options.adapter_index
        << ", channel=" << +g_options.channel << ", port=" << g_options.port << '\n';
    agilink::AgilinkLogger::init(stdout, agilink::LogLevel::INFO);
    const auto start = std::chrono::steady_clock::now();
    const int result = RUN_ALL_TESTS();
    const double total_ms = std::chrono::duration<double, std::milli>(
        std::chrono::steady_clock::now() - start).count();
    std::cout << "Total elapsed including connection, setup and teardown: " << total_ms << " ms\n";
    agilink::AgilinkLogger::shutdown();
    return result;
  } catch (const std::exception& error) {
    std::cerr << error.what() << '\n';
    return 1;
  }
}
