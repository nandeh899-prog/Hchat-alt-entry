package com.aeonlab.toolkit.hooks.items.keywordreply;
public class EdgeTokenRegression {
 public static void main(String[] args) {
  if (!KeywordReplyEdgeToken.generate(0L).equals("52BC7A17B50DFEC9-28C4394775C8751CD2F6859C030C06DB1489ACAB3B3A7651831FC26895177ED6")) throw new AssertionError("Edge token vector 0");
  if (!KeywordReplyEdgeToken.generate(1700000000000L).equals("2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2")) throw new AssertionError("Edge token vector 1700000000000");
  if (!KeywordReplyEdgeToken.generate(1796868000123L).equals("8351BC8ABC23DA2F-658DB67B2D96660A79104D5A391E8E7A39778C7959C01C063D5F7FB6DC9184E9")) throw new AssertionError("Edge token vector 1796868000123");
  if (!KeywordReplyEdgeToken.generate(1796868299999L).equals("8351BC8ABC23DA2F-658DB67B2D96660A79104D5A391E8E7A39778C7959C01C063D5F7FB6DC9184E9")) throw new AssertionError("Edge token vector 1796868299999");
  if (!KeywordReplyEdgeToken.generate(1796868300000L).equals("E3C084A06D797874-ADB1BDA99171BE0FAF082F878AA1006ABA7BF81A584B6EDE691EB2C4937C8D1A")) throw new AssertionError("Edge token vector 1796868300000");
  if (!KeywordReplyEdgeToken.generate(1800000000000L).equals("99E54519B490BE5C-E162DB0977FBDCB9B86DD8148BF1BCDC3C0303176CE39852A42B415935C20654")) throw new AssertionError("Edge token vector 1800000000000");
  System.out.println("Edge v2 upstream token vectors passed");
 }
}
