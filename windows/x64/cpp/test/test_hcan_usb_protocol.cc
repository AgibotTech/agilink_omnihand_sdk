// Copyright (c) 2026, Agibot Co., Ltd.
// AGILINK OmniHand SDK is licensed under Mulan PSL v2.
#include <gtest/gtest.h>

#include "../src/can/hcan_device_usb.h"

namespace {
namespace wire = agilink::omnihand::hcan_usb;

std::vector<uint8_t> TactilePacket(size_t count) {
  std::vector<uint8_t> packet(8 + count * 76);
  packet[0] = 0xa1;
  for (size_t i = 0; i < count; ++i) {
    auto* record = packet.data() + 4 + i * 76;
    wire::Write32(record, (0x00340801U << 3) | 4);
    wire::Write32(record + 4, static_cast<uint32_t>(1000 + i));
    wire::Write32(record + 8, 0xc000 | (15 << 7));
    record[12] = static_cast<uint8_t>(count);
    record[13] = static_cast<uint8_t>(i);
    for (size_t j = 2; j < 64; ++j) {
      record[12 + j] = static_cast<uint8_t>(i * 62 + j - 2);
    }
  }
  wire::FinishPacket(packet.data(), packet.size());
  return packet;
}

TEST(HcanUsbProtocol, RecognizesOnlyVerifiedMiniIAndMiniIILayouts) {
  wire::DeviceLayout layout;
  std::array<wire::ChannelLayout, 2> channels{{{0, 0x81, 1, 0x82, 64}, {}}};
  ASSERT_TRUE(wire::DescribeLayout(channels, 1, &layout));
  EXPECT_EQ(layout.device_type, 0x1700U);
  EXPECT_FALSE(layout.fixed_records);
  channels = {{{0, 0x82, 1, 0x83, 512}, {1, 0x86, 5, 0x84, 512}}};
  ASSERT_TRUE(wire::DescribeLayout(channels, 2, &layout));
  EXPECT_EQ(layout.channel_count, 2);
  EXPECT_TRUE(layout.fixed_records);
  channels[1].reply_in = 0x83;
  EXPECT_FALSE(wire::DescribeLayout(channels, 2, &layout));
}

TEST(HcanUsbProtocol, EncodesFdAndClassicFramesWithVerifiedWireFlags) {
  std::array<uint8_t, 84> packet{};
  const std::array<uint8_t, 9> data{1, 2, 3, 4, 5, 6, 7, 8, 9};
  const auto size = wire::Encode(packet.data(), 0x00340801, data.data(),
                                  data.size(), true, true);
  ASSERT_EQ(size, 32U);
  EXPECT_TRUE(wire::ValidPacket(packet.data(), size));
  EXPECT_EQ(wire::Read32(packet.data()), 0x000702a2U);
  EXPECT_EQ(wire::Read32(packet.data() + 4), (0x00340801U << 3) | 4);
  EXPECT_EQ(wire::Read32(packet.data() + 12), 0x00300480U);
  EXPECT_EQ(packet[24], 9);
  EXPECT_EQ(packet[25], 0);
  EXPECT_EQ(wire::Encode(packet.data(), 0x601, data.data(), 8, false, false, true), 84U);
  EXPECT_EQ(wire::Read32(packet.data() + 4), 0x601U << 21);
  EXPECT_EQ(wire::Read32(packet.data() + 12), 8U << 7);
  EXPECT_EQ(wire::Encode(packet.data(), 0x800, nullptr, 0, false, false), 0U);
}

TEST(HcanUsbProtocol, FiveFrameTactileReplySurvivesEveryUsbSplit) {
  for (bool fixed : {false, true}) {
    const auto packet = TactilePacket(5);
    for (size_t split = 1; split < packet.size(); ++split) {
      wire::StreamDecoder stream;
      std::vector<wire::Frame> frames;
      const auto receive = [&](const uint8_t* bytes, size_t length) {
        return wire::Decode(bytes, length, [&](const wire::Frame& frame) {
          frames.push_back(frame);
        }, fixed);
      };
      ASSERT_TRUE(stream.Append(packet.data(), split, receive));
      EXPECT_TRUE(frames.empty());
      ASSERT_TRUE(stream.Append(packet.data() + split, packet.size() - split, receive));
      ASSERT_EQ(frames.size(), 5U);
      for (size_t i = 0; i < frames.size(); ++i) {
        EXPECT_EQ(frames[i].id, 0x00340801U);
        EXPECT_TRUE(frames[i].fd);
        EXPECT_EQ(frames[i].length, 64);
        EXPECT_EQ(frames[i].data[0], 5);
        EXPECT_EQ(frames[i].data[1], i);
        for (size_t j = 2; j < 64; ++j) {
          EXPECT_EQ(frames[i].data[j], static_cast<uint8_t>(i * 62 + j - 2));
        }
      }
    }
  }
}

TEST(HcanUsbProtocol, CoalescedPacketsAndMoreThan64FramesAreNotDiscarded) {
  auto packets = TactilePacket(80);
  const auto next = TactilePacket(5);
  packets.insert(packets.end(), next.begin(), next.end());
  wire::StreamDecoder stream;
  size_t frames = 0;
  for (size_t offset = 0; offset < packets.size(); offset += 2048) {
    ASSERT_TRUE(stream.Append(packets.data() + offset,
        std::min<size_t>(2048, packets.size() - offset),
        [&](const uint8_t* packet, size_t length) {
          return wire::Decode(packet, length, [&](const wire::Frame&) { ++frames; }, true);
        }));
  }
  EXPECT_EQ(frames, 85U);
}

TEST(HcanUsbProtocol, ClassicFramesUseTheAdaptersFixedOrCompactRecordLayout) {
  for (bool fixed : {false, true}) {
    std::vector<uint8_t> packet(fixed ? 84 : 28);
    packet[0] = 0xa1;
    wire::Write32(packet.data() + 4, 0x581U << 21);
    wire::Write32(packet.data() + 12, 8U << 7);
    packet[16] = 0x41;
    wire::FinishPacket(packet.data(), packet.size());
    int received = 0;
    ASSERT_TRUE(wire::Decode(packet.data(), packet.size(), [&](const wire::Frame& frame) {
      ++received;
      EXPECT_EQ(frame.id, 0x581U);
      EXPECT_FALSE(frame.fd);
      EXPECT_EQ(frame.data[0], 0x41);
    }, fixed));
    EXPECT_EQ(received, 1);
  }
}

TEST(HcanUsbProtocol, BadChecksumOrMalformedTailCannotCompleteAPartialReply) {
  auto packet = TactilePacket(5);
  int received = 0;
  packet.back() ^= 1;
  EXPECT_FALSE(wire::Decode(packet.data(), packet.size(),
      [&](const wire::Frame&) { ++received; }, true));
  EXPECT_EQ(received, 0);
  packet.resize(packet.size() - 4);
  wire::FinishPacket(packet.data(), packet.size());
  EXPECT_FALSE(wire::Decode(packet.data(), packet.size(),
      [&](const wire::Frame&) { ++received; }, true));
  EXPECT_EQ(received, 0);
}

TEST(HcanUsbProtocol, TxStatusControllerErrorsAndRemoteFramesAreExcluded) {
  auto packet = TactilePacket(4);
  wire::Write32(packet.data() + 12, 0xc000 | (15 << 7) | 8);
  wire::Write32(packet.data() + 4 + 76, (0x123U << 3) | 6);
  wire::Write32(packet.data() + 12 + 76 * 2, 0xc000 | (15 << 7) | 0x10);
  wire::FinishPacket(packet.data(), packet.size());
  int received = 0;
  ASSERT_TRUE(wire::Decode(packet.data(), packet.size(), [&](const wire::Frame& frame) {
    ++received;
    EXPECT_EQ(frame.data[1], 3);
  }, true));
  EXPECT_EQ(received, 1);
}
}  // namespace
