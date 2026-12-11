package com.odyssey.fitnessapp.nutrition.plan;

/** Reads the user's own description of the body they want and chooses the planner's inputs. */
public interface GoalCoach {

    boolean isConfigured();

    /**
     * @throws GoalCoachUnavailableException when the model can't be reached or fails; the plan
     *         is then made from the questionnaire alone
     */
    CoachAdvice advise(GoalQuestionnaire answers);
}
