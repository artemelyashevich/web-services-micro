package com.elyashevich.utills.lock.aspect;

import com.elyashevich.utills.lock.DistributedLock;
import com.elyashevich.utills.lock.LockService;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

@Aspect
@RequiredArgsConstructor
public class DistributedLockAspect {

    private static final ExpressionParser PARSER = new SpelExpressionParser();

    private final LockService lockService;

    @Around("@annotation(distributedLock)")
    public Object around(ProceedingJoinPoint joinPoint, DistributedLock distributedLock) throws Throwable {
        StandardEvaluationContext context = evaluationContext(joinPoint);

        boolean shouldLock = Boolean.TRUE.equals(
            PARSER.parseExpression(distributedLock.condition()).getValue(context, Boolean.class)
        );
        if (!shouldLock) {
            return joinPoint.proceed();
        }

        String lockKey = PARSER.parseExpression(distributedLock.key()).getValue(context, String.class);

        try {
            return lockService.tryWithLock(
                lockKey,
                () -> proceedUnchecked(joinPoint),
                distributedLock.waitMillis(),
                distributedLock.leaseMillis()
            );
        } catch (ProceedingFailedException wrapped) {
            throw wrapped.getCause();
        }
    }

    private static Object proceedUnchecked(ProceedingJoinPoint joinPoint) {
        try {
            return joinPoint.proceed();
        } catch (Throwable throwable) {
            throw new ProceedingFailedException(throwable);
        }
    }

    private static StandardEvaluationContext evaluationContext(ProceedingJoinPoint joinPoint) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String[] parameterNames = signature.getParameterNames();
        Object[] args = joinPoint.getArgs();
        for (int i = 0; i < parameterNames.length; i++) {
            context.setVariable(parameterNames[i], args[i]);
        }
        return context;
    }

    private static final class ProceedingFailedException extends RuntimeException {

        private ProceedingFailedException(Throwable cause) {
            super(cause);
        }
    }
}
