# AGILINK OmniHand SDK C++ Unit Tests

**API note:** For **OmniHand 2025 (O10)**, factory and broadcast APIs in the C++ headers use `std::uint8_t` for `hand_device_id` and `canfd_*` indices; tests use integer literals with implicit conversion. See `release/doc/en/API_CPP_O10.md`.

This directory contains GoogleTest-based unit tests for all OmniHand products:
- **OmniHand 2025 (O10)** - 10 DOF with 1D tactile sensors
- **OmniHand Pro 2025 (O12)** - 12 DOF with 3D tactile sensors
- **OmniHand 3 Lite (H3L)** - 4 DOF, gesture control via OmniHand3LiteGesture enum

## Building Tests

Tests are disabled by default. To enable tests, configure CMake with:

```bash
cmake -DBUILD_CPP_TESTS=ON ..
cmake --build .
```

Or if building from the project root:

```bash
cmake -DBUILD_CPP_TESTS=ON -B build
cmake --build build
```

Internal protocol and maintenance cases are excluded by default. SDK maintainers can enable them in a source build with `-DOMNIHAND_BUILD_INTERNAL_TESTS=ON`; these cases require the internal headers.

## Running Tests

H3L supports SocketCAN on Linux. Select the interface with `--can-if`
(default `can0`); use `--model m` for Lite M (default Lite S):

```sh
test_omnihand_3_lite -d socketcan --can-if can0
test_omnihand_3_lite -d socketcan --can-if can1 --model m
```

OP3 supports ZLG CAN, HCAN, SocketCAN (Linux), and RS485. Choose the
transport with `-d`; RS485 uses 460800 baud and requires a serial port:

```sh
test_omnipicker_3 -d hcan
test_omnipicker_3 -d rs485 -p /dev/ttyUSB0
test_omnipicker_3 -d rs485 /dev/ttyUSB0
test_omnipicker_3.exe -d rs485 -p COM7
```

Timestamped interfaces are tested in the existing O10, O12, H3L,
H3UM and OP3 executables. Select them after connecting the corresponding device:

```sh
test_omnihand_2025 -d hcan --gtest_filter="*WithTimestamp*"
```

Logs print local dates with six fractional digits, e.g. `2026-10-30 14:43:42.123456`.
See [C++ timestamped feedback](../TIMESTAMPED_FEEDBACK.md#验证) for all product commands,
the hardware-free date-format test, and API/clock semantics.

After building, run tests using CTest:

```bash
cd build
ctest
```

Or run individual test executables:

```bash
# Run O10 tests (default frequency: 10 Hz)
./cpp/test/test_omnihand_2025

# Run O10 tests with custom frequency (5-500 Hz)
./cpp/test/test_omnihand_2025 -f 20

# Run O12 tests (default frequency: 10 Hz)
./cpp/test/test_omnihand_pro_2025

# Run O12 tests with custom frequency (5-500 Hz)
./cpp/test/test_omnihand_pro_2025 -f 33

# Run H3L tests
./cpp/test/test_omnihand_3_lite

# H3UM: select the physical hand as well as the CAN adapter/channel
./bin/omnihand/test/test_omnihand_3_ultra_m -d zlgcan -i 0 -c 1 --hand right
```

H3UM defaults to `--hand left`; use `--hand right` for a right hand. The hand
side selects the preset and angle conversion tables; revision detection selects
T1.3/T1.5 independently. `--hand-type` is also accepted.

### Request Frequency Parameter

O10 and O12 test programs support a `-f FREQ` parameter to set the CAN request frequency:

- **Range**: 5-500 Hz
- **Default**: 10 Hz
- **Usage**: `./test_omnihand_2025 -f 20` (sets frequency to 20 Hz)


## Test Structure

Each test file (`test_omnihand_*.cc`) contains:

- **Factory Method Tests**: Verify object creation
- **Initialization Tests**: Test device initialization (requires hardware)
- **Device Info Tests**: Test device ID and vendor info
- **Motor Control Tests**: Test position, velocity, and angle control (requires hardware)
- **Sensor Tests**: Test tactile sensors and error reports (requires hardware)
- **Kinematics Tests**: Test forward kinematics calculations

## Hardware Requirements

Most tests require actual hardware to be connected:
- ZLG USB CANFD adapter
- OmniHand device connected and powered on

Tests that don't require hardware:
- Factory method creation
- Device info (without Init)
- Device ID setting

## Note

Tests are designed to gracefully handle missing hardware:
- Tests check `Init()` result before performing hardware-dependent operations
- Tests won't fail if hardware is not available (they will skip hardware-dependent assertions)

For CI/CD environments without hardware, you may want to:
1. Mock the hardware interfaces
2. Skip hardware-dependent tests
3. Use test fixtures that simulate hardware responses

## More Information

- [中文文档](README_zh_cn.md)
