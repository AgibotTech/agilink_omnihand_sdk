// Copyright (c) 2025, Agibot Co., Ltd.
// AGILINK OmniHand SDK is licensed under Mulan PSL v2.

/**
 * @file device_scanner.h
 * @brief Device scanners (public API)
 * @author SDK Team
 * @date 2025
 **/

#ifndef AGILINK_OMNIHAND_DEVICE_SCANNER_H
#define AGILINK_OMNIHAND_DEVICE_SCANNER_H

#include <string>
#include <vector>

#include "omnihand/export_symbols.h"
#include "omnihand/utils.h"

namespace agilink {
namespace omnihand {

AGIBOT_EXPORT std::vector<ScannedCanfdDeviceInfo> ScanZlgCanfdDevices();
AGIBOT_EXPORT std::vector<ScannedCanfdDeviceInfo> ScanHcanDevices();
// Windows: PCAN identities are device GUIDs (channel handles on older drivers).
// macOS: MacCAN exposes USB handles; identities can change after reattachment.
// Returns empty on Linux; use ScanSocketCanDevices() for PEAK interfaces.
// Use the returned serial_number unchanged in CanConnectionInfo.
AGIBOT_EXPORT std::vector<ScannedCanfdDeviceInfo> ScanPcanDevices();
// Linux: includes PEAK interfaces using SocketCAN. Empty on other platforms.
AGIBOT_EXPORT std::vector<ScannedCanfdDeviceInfo> ScanSocketCanDevices();
AGIBOT_EXPORT std::vector<ScannedSerialDeviceInfo> ScanSerialDevices();

// Lists accessible native USB devices with readable USB serial numbers.
// Currently supports OmniPicker 2025. Does not claim interfaces.
AGIBOT_EXPORT std::vector<ScannedUsbDeviceInfo> ScanUsbDevices();

}  // namespace omnihand
}  // namespace agilink

#endif  // AGILINK_OMNIHAND_DEVICE_SCANNER_H
