/* SPDX-License-Identifier: GPL-3.0-only */

#include "dictionary/structure/v2/ver2_pt_node_array_reader.h"

#include <gtest/gtest.h>

namespace latinime {
namespace {

TEST(Ver2PtNodeArrayReaderTest, LastArrayCanEndAtEndOfBuffer) {
    // One terminal node without children, shortcuts, bigrams, or a forward link.
    const uint8_t buffer[] = {1, 0x10, 'a', 100};
    const Ver2PtNodeArrayReader reader(ReadOnlyByteArrayView(buffer, sizeof(buffer)));

    int nodeCount = 0;
    int firstNode = NOT_A_DICT_POS;
    ASSERT_TRUE(reader.readPtNodeArrayInfoAndReturnIfValid(0, &nodeCount, &firstNode));
    EXPECT_EQ(1, nodeCount);
    EXPECT_EQ(1, firstNode);

    int nextArray = 0;
    EXPECT_TRUE(reader.readForwardLinkAndReturnIfValid(sizeof(buffer), &nextArray));
    EXPECT_EQ(NOT_A_DICT_POS, nextArray);
}

} // namespace
} // namespace latinime
