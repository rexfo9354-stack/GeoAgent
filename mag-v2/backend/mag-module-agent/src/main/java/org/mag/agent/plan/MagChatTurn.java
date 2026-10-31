package org.mag.agent.plan;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 智航对话的一轮（仅 user / assistant），供追问时继承话题。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MagChatTurn {
    private String role;
    private String content;
}
