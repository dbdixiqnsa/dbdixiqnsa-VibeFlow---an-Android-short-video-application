package com.tiktok.android_app.test

import com.tiktok.android_app.data.MockDataGenerator
import com.tiktok.android_app.model.Comment

/**
 * 测试评论数据生成
 */
object CommentTest {
    
    fun testCommentGeneration() {
        println("=== 测试评论数据生成 ===")
        
        // 生成测试评论数据
        val comments = MockDataGenerator.generateMockComments(1L)
        
        println("生成的评论数量: ${comments.size}")
        
        comments.forEachIndexed { index, comment ->
            println("\n评论 $index:")
            println("  内容: ${comment.content}")
            println("  回复数量: ${comment.replies.size}")
            println("  replyCount字段: ${comment.replyCount}")
            
            if (comment.replies.isNotEmpty()) {
                println("  回复列表:")
                comment.replies.forEachIndexed { replyIndex, reply ->
                    println("    回复 $replyIndex: ${reply.content}")
                }
            } else {
                println("  没有回复")
            }
        }
        
        println("\n=== 测试完成 ===")
    }
}
