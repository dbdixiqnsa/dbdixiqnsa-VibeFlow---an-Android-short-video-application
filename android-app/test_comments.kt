// 测试评论数据生成
import com.tiktok.android_app.data.MockDataGenerator
import com.tiktok.android_app.model.Comment

fun main() {
    // 生成测试评论数据
    val comments = MockDataGenerator.generateMockComments(1L)
    
    println("生成的评论数量: ${comments.size}")
    
    comments.forEachIndexed { index, comment ->
        println("评论 $index:")
        println("  内容: ${comment.content}")
        println("  回复数量: ${comment.replies.size}")
        println("  replyCount字段: ${comment.replyCount}")
        
        comment.replies.forEachIndexed { replyIndex, reply ->
            println("    回复 $replyIndex: ${reply.content}")
        }
        println()
    }
}
