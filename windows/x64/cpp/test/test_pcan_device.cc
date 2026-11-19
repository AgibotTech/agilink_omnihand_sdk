// Copyright (c) 2026, Agibot Co., Ltd.
// AGILINK OmniHand SDK is licensed under Mulan PSL v2.

#ifdef _WIN32
#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#else
#include <unistd.h>
#endif
#include <PCANBasic.h>

#include <gtest/gtest.h>

#include <array>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstring>
#include <deque>
#include <mutex>
#include <set>
#include <string>
#include <vector>

#include "can/pcan_device.h"

namespace {

std::mutex g_mutex;
std::deque<TPCANMsgFD> g_received;
std::set<TPCANHandle> g_initialized;
std::vector<TPCANHandle> g_closed;
TPCANMsgFD g_sent{};
TPCANMsg g_classic_sent{};
TPCANStatus g_init_status = PCAN_ERROR_OK;
TPCANStatus g_write_status = PCAN_ERROR_OK;
std::atomic<TPCANStatus> g_read_status{PCAN_ERROR_OK};
bool g_fd_capable = true;
bool g_has_guid = true;
bool g_event_ok = true;
std::string g_timing;
int g_device_count = 2;
#ifndef _WIN32
int g_pipe[2] = {-1, -1};
#endif

class PcanDeviceTest : public testing::Test {
 protected:
  void SetUp() override {
    g_received.clear();
    g_initialized.clear();
    g_closed.clear();
    g_sent = {};
    g_classic_sent = {};
    g_init_status = PCAN_ERROR_OK;
    g_write_status = PCAN_ERROR_OK;
    g_read_status.store(PCAN_ERROR_OK);
    g_fd_capable = true;
    g_has_guid = true;
    g_event_ok = true;
    g_device_count = 2;
#ifndef _WIN32
    ASSERT_EQ(pipe(g_pipe), 0);
#endif
  }

  void TearDown() override {
    EXPECT_TRUE(g_initialized.empty());
#ifndef _WIN32
    close(g_pipe[0]);
    close(g_pipe[1]);
#endif
  }

  std::shared_ptr<agilink::omnihand::DeviceContext> Context(
      uint8_t channel = 0) {
    auto context = std::make_shared<agilink::omnihand::DeviceContext>();
    agilink::omnihand::CanConnectionInfo can;
    can.adapter = agilink::omnihand::CanConnectionInfo::UsbCanAdapter::PCAN;
    can.channel = channel;
    context->can = can;
    return context;
  }
};

TEST_F(PcanDeviceTest, GroupsChannelsByGuidWithoutUsingMutableDeviceId) {
  const auto adapters = agilink::omnihand::PcanDevice::ScanDevices();
  ASSERT_EQ(adapters.size(), 1);
  EXPECT_EQ(adapters[0].num_channels, 2);
  EXPECT_EQ(adapters[0].serial_number, "test-guid");
  g_has_guid = false;
  const auto fallback = agilink::omnihand::PcanDevice::ScanDevices();
  ASSERT_EQ(fallback.size(), 2);
  EXPECT_NE(fallback[0].serial_number, fallback[1].serial_number);
}

TEST_F(PcanDeviceTest, ValidatesSelectionAndFdCapability) {
  auto context = Context();
  context->can->adapter_index = 9;
  EXPECT_FALSE(agilink::omnihand::PcanDevice(context).IsInit());
  context = Context(8);
  EXPECT_FALSE(agilink::omnihand::PcanDevice(context).IsInit());
  context = Context();
  context->can->serial_number = "missing-guid";
  EXPECT_FALSE(agilink::omnihand::PcanDevice(context).IsInit());
  g_fd_capable = false;
  EXPECT_FALSE(agilink::omnihand::PcanDevice(Context()).IsInit());
  agilink::omnihand::PcanDevice classic(Context(), false);
  EXPECT_TRUE(classic.IsInit());
}

TEST_F(PcanDeviceTest, PadsDlcAndPreservesFrameFormat) {
  agilink::omnihand::PcanDevice device(Context());
  ASSERT_TRUE(device.IsInit());
  std::array<unsigned char, 9> payload = {1, 2, 3, 4, 5, 6, 7, 8, 9};
  ASSERT_EQ(device.SendFrame(0x12345, payload.data(), payload.size()), 0);
  EXPECT_EQ(g_sent.DLC, 9);
  EXPECT_EQ(g_sent.MSGTYPE, PCAN_MESSAGE_EXTENDED | PCAN_MESSAGE_FD | PCAN_MESSAGE_BRS);
  EXPECT_EQ(g_sent.DATA[8], 9);
  EXPECT_EQ(g_sent.DATA[9], 0);
  EXPECT_EQ(g_sent.DATA[11], 0);
  EXPECT_EQ(device.SendFrame(0x123, nullptr, 0), 0);
  EXPECT_EQ(g_sent.MSGTYPE, PCAN_MESSAGE_FD | PCAN_MESSAGE_BRS);
  EXPECT_EQ(device.SendFrame(0x123, nullptr, 1), -1);
  EXPECT_EQ(device.SendFrame(0x123, payload.data(), 65), -1);
  EXPECT_EQ(device.SendFrame(0x20000000, payload.data(), 1), -1);
  g_write_status = PCAN_ERROR_QXMTFULL;
  EXPECT_EQ(device.SendFrame(0x123, payload.data(), 1), -1);
}

TEST_F(PcanDeviceTest, SendsClassicFramesOnFdAndClassicAdapters) {
  class ClassicSender : public agilink::omnihand::PcanDevice {
   public:
    explicit ClassicSender(std::shared_ptr<agilink::omnihand::DeviceContext> context)
        : PcanDevice(std::move(context), false) {}
    int SendClassic() { return SendClassicFrame(0x123, nullptr, 0); }
  };
  {
    ClassicSender device(Context());
    ASSERT_TRUE(device.IsInit());
    EXPECT_EQ(device.SendClassic(), 0);
    EXPECT_EQ(g_sent.MSGTYPE, PCAN_MESSAGE_STANDARD);
  }
  g_fd_capable = false;
  ClassicSender device(Context());
  ASSERT_TRUE(device.IsInit());
  EXPECT_EQ(device.SendClassic(), 0);
  EXPECT_EQ(g_classic_sent.MSGTYPE, PCAN_MESSAGE_STANDARD);
  EXPECT_EQ(device.SendFrame(1, nullptr, 0), -1);
}

TEST_F(PcanDeviceTest, KeepsOtherChannelsAliveAndRejectsDuplicateOwnership) {
  agilink::omnihand::PcanDevice first(Context());
  ASSERT_TRUE(first.IsInit());
  {
    agilink::omnihand::PcanDevice duplicate(Context());
    EXPECT_FALSE(duplicate.IsInit());
    agilink::omnihand::PcanDevice second(Context(1));
    ASSERT_TRUE(second.IsInit());
    EXPECT_EQ(g_initialized.size(), 2);
  }
  EXPECT_TRUE(first.IsInit());
  EXPECT_EQ(g_initialized.size(), 1);
  ASSERT_EQ(g_closed.size(), 1);
  EXPECT_EQ(g_closed[0], PCAN_USBBUS2);
  EXPECT_EQ(first.SendFrame(1, nullptr, 0), 0);
}

TEST_F(PcanDeviceTest, CleansUpInitializationFailuresAndUsesProductTiming) {
  g_init_status = PCAN_ERROR_ILLHW;
  EXPECT_FALSE(agilink::omnihand::PcanDevice(Context()).IsInit());
  g_init_status = PCAN_ERROR_OK;
  g_event_ok = false;
  EXPECT_FALSE(agilink::omnihand::PcanDevice(Context()).IsInit());
  EXPECT_TRUE(g_initialized.empty());
  g_event_ok = true;
  agilink::omnihand::PcanDevice device(Context(), true, true);
  EXPECT_TRUE(device.IsInit());
  EXPECT_NE(g_timing.find("data_tseg1=12,data_tseg2=3"), std::string::npos);
}

TEST_F(PcanDeviceTest, DispatchesReceiveDataWithHardwareTimestamps) {
  // A transient bus warning must not permanently stop the receive worker.
  g_read_status.store(PCAN_ERROR_BUSHEAVY);
  agilink::omnihand::PcanDevice device(Context());
  ASSERT_TRUE(device.IsInit());
  std::mutex mutex;
  std::condition_variable ready;
  std::vector<agilink::omnihand::CanfdFrame> received;
  device.SetCallback([&](const agilink::omnihand::CanfdFrame& frame) {
    std::lock_guard<std::mutex> lock(mutex);
    received.push_back(frame);
    ready.notify_one();
  });
  {
    std::lock_guard<std::mutex> lock(g_mutex);
    TPCANMsgFD frame{};
    frame.ID = 0x12345;
    frame.MSGTYPE = PCAN_MESSAGE_FD | PCAN_MESSAGE_EXTENDED;
    frame.DLC = 9;
    frame.DATA[0] = 42;
    g_received.push_back(frame);
    frame.MSGTYPE = PCAN_MESSAGE_STATUS;
    g_received.push_back(frame);
  }
  {
    std::unique_lock<std::mutex> lock(mutex);
    ASSERT_TRUE(ready.wait_for(lock, std::chrono::seconds(1),
                              [&] { return !received.empty(); }));
    EXPECT_EQ(received[0].len_, 12);
    EXPECT_EQ(received[0].data_[0], 42);
    EXPECT_EQ(received[0].receive_timestamp.source,
              agilink::omnihand::TimestampSource::DEVICE);
    EXPECT_EQ(received[0].receive_timestamp.source_time_us, 123456);
  }
  // Join before destroying objects captured by the callback.
  EXPECT_EQ(device.CloseDevice(), 0);
  EXPECT_EQ(received.size(), 1);
}

TEST_F(PcanDeviceTest, NoHardwareReturnsWithoutInitializingAnyChannel) {
  g_device_count = 0;
  EXPECT_TRUE(agilink::omnihand::PcanDevice::ScanDevices().empty());
  const auto start = std::chrono::steady_clock::now();
  EXPECT_FALSE(agilink::omnihand::PcanDevice(Context()).IsInit());
  EXPECT_LT(std::chrono::steady_clock::now() - start, std::chrono::seconds(1));
}

}  // namespace

// Link-time PCAN-Basic substitute: these tests do not open real CAN hardware.
extern "C" {
TPCANStatus __stdcall CAN_GetValue(TPCANHandle channel, TPCANParameter parameter,
                                   void* buffer, DWORD length) {
  if (parameter == PCAN_ATTACHED_CHANNELS_COUNT) {
    *static_cast<uint32_t*>(buffer) = g_device_count;
  } else if (parameter == PCAN_ATTACHED_CHANNELS) {
    auto* info = static_cast<TPCANChannelInformation*>(buffer);
    for (int i = 0; i < g_device_count; ++i) {
      info[i] = {};
      info[i].channel_handle = static_cast<TPCANHandle>(PCAN_USBBUS1 + i);
      info[i].device_type = PCAN_USB;
      info[i].controller_number = i;
      info[i].device_features = g_fd_capable ? FEATURE_FD_CAPABLE : 0;
      info[i].device_id = 7;  // Deliberately identical and mutable.
      std::strcpy(info[i].device_name, "Mock PCAN USB");
    }
  } else if (parameter == PCAN_DEVICE_GUID && g_has_guid) {
    std::strcpy(static_cast<char*>(buffer), "test-guid");
#ifndef _WIN32
  } else if (parameter == PCAN_RECEIVE_EVENT && g_event_ok) {
    *static_cast<int*>(buffer) = g_pipe[0];
#endif
  } else {
    return PCAN_ERROR_ILLPARAMTYPE;
  }
  return PCAN_ERROR_OK;
}

TPCANStatus __stdcall CAN_SetValue(TPCANHandle, TPCANParameter, void*, DWORD) {
  return g_event_ok ? PCAN_ERROR_OK : PCAN_ERROR_ILLPARAMVAL;
}

TPCANStatus __stdcall CAN_InitializeFD(TPCANHandle channel, TPCANBitrateFD timing) {
  g_timing = timing;
  if (g_init_status == PCAN_ERROR_OK) g_initialized.insert(channel);
  return g_init_status;
}

TPCANStatus __stdcall CAN_Initialize(TPCANHandle channel, TPCANBaudrate,
                                    TPCANType, DWORD, WORD) {
  if (g_init_status == PCAN_ERROR_OK) g_initialized.insert(channel);
  return g_init_status;
}

TPCANStatus __stdcall CAN_Uninitialize(TPCANHandle channel) {
  g_closed.push_back(channel);
  g_initialized.erase(channel);
  return PCAN_ERROR_OK;
}

TPCANStatus __stdcall CAN_ReadFD(TPCANHandle, TPCANMsgFD* message,
                                TPCANTimestampFD* timestamp) {
  const auto status = g_read_status.exchange(PCAN_ERROR_OK);
  if (status != PCAN_ERROR_OK) return status;
  std::lock_guard<std::mutex> lock(g_mutex);
  if (g_received.empty()) return PCAN_ERROR_QRCVEMPTY;
  *message = g_received.front();
  g_received.pop_front();
  *timestamp = 123456;
  return PCAN_ERROR_OK;
}

TPCANStatus __stdcall CAN_Read(TPCANHandle, TPCANMsg*, TPCANTimestamp*) {
  return PCAN_ERROR_QRCVEMPTY;
}

TPCANStatus __stdcall CAN_WriteFD(TPCANHandle, TPCANMsgFD* message) {
  g_sent = *message;
  return g_write_status;
}

TPCANStatus __stdcall CAN_Write(TPCANHandle, TPCANMsg* message) {
  g_classic_sent = *message;
  return g_write_status;
}

TPCANStatus __stdcall CAN_GetErrorText(TPCANStatus, WORD, LPSTR buffer) {
  std::strcpy(buffer, "mock PCAN error");
  return PCAN_ERROR_OK;
}
}  // extern "C"
